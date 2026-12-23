package com.op_flow_service_orders_existing_patient_utkal_dev;

import com.medvista.qa.opflow.OpFlowConfig;
import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowNetworkInspector;
import com.medvista.qa.opflow.OpFlowMasterDataResolver;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.ExecutionConfig;
import com.medvista.qa.opflow.OpFlowDatasets.OpFlowDataset;
import com.medvista.qa.opflow.OpFlowDatasets.ServiceOrdersExistingPatientDataset;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitUntilState;
import com.op_flow_lab_orders_utkal_dev.LabResultingPage;
import com.op_flow_lab_orders_utkal_dev.SampleCollectionPage;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;
import com.op_flow_medication_orders_utkal_dev.PatientRegistrationPage.PatientData;
import com.medvista.qa.opflow.OpFlowReportGenerator;
import com.op_flow_radiology_orders_utkal_dev.RisConductAndReportPage;
import com.op_flow_service_orders_existing_patient_utkal_dev.ExistingPatientServiceOrderPage.ExistingServicePatient;
import com.op_flow_service_orders_utkal_dev.NewServiceOrderPage.OrderedServicePair;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * End-to-End OP Flow New Service Orders (Existing Patient) Runner:
 * 1. Admin Login
 * 2. FDM -> Billing -> New Service Order -> Search & Select Existing Patient (NO new registration)
 * 3. Select Ordering Physician (Dr. Utkal Consultant), Add Lab & Radiology Items, Commit Bill
 * 4. Login as Utkal Consultant (configured Consultant) -> Sample Collection & Dispatch (Lab)
 * 5. Lab Sample Receipt, Resulting & Release (as configured Consultant)
 * 6. RIS Exam Check-In & Mark Conducted (as configured Consultant / Admin fallback if modalities absent)
 * 7. RIS Reporting, Release Complete & Released Reports Verification
 */
public class OpFlowServiceOrdersExistingPatient {

    public static void main(String[] args) {
        ExecutionConfig execCfg = OpFlowDatasets.getExecutionConfig();
        OpFlowDataset dataset = OpFlowDatasets.getActiveDataset();
        ServiceOrdersExistingPatientDataset svcCfg = dataset.serviceOrdersExistingPatient();
        String baseUrl = OpFlowConfig.getRequired("base.url");
        String adminUser = OpFlowConfig.getRequired("admin.username");
        String adminPass = OpFlowConfig.getRequired("admin.password");
        String orderingPhysician = svcCfg.orderingPhysician();
        String serviceUser = OpFlowConfig.getRequired(svcCfg.usernameKey());
        String servicePass = OpFlowConfig.getRequired(svcCfg.passwordKey());

        ExistingPatientServiceOrderPage existingSvcPage = new ExistingPatientServiceOrderPage();
        SampleCollectionPage sampleCollectionPage = new SampleCollectionPage();
        LabResultingPage labResultingPage = new LabResultingPage();
        RisConductAndReportPage risPage = new RisConductAndReportPage();

        OpFlowReportGenerator report = new OpFlowReportGenerator();
        report.setSuiteTitle("OpFlowServiceOrdersExistingPatient.main");
        report.setEnvironmentUrl(baseUrl);
        // patient profile captured in OpFlowContext

        Playwright.CreateOptions createOptions = new Playwright.CreateOptions()
                .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"));

        try (Playwright playwright = Playwright.create(createOptions)) {
            List<String> chromiumArgs = new ArrayList<>(List.of("--kiosk-printing", "--disable-print-preview"));
            if (!execCfg.headless()) {
                chromiumArgs.add("--start-maximized");
            }
            BrowserType.LaunchOptions launchOptions = new BrowserType.LaunchOptions()
                    .setHeadless(execCfg.headless())
                    .setArgs(chromiumArgs);
            if ("chrome".equalsIgnoreCase(execCfg.browser())) {
                launchOptions.setChannel("chrome");
            }
            Browser browser = playwright.chromium().launch(launchOptions);
            Browser.NewContextOptions ctxOpts = new Browser.NewContextOptions().setIgnoreHTTPSErrors(true);
            if (!execCfg.headless()) {
                ctxOpts.setViewportSize(null);
            } else {
                ctxOpts.setViewportSize(1920, 1080);
            }
            BrowserContext context = browser.newContext(ctxOpts);
            context.setDefaultTimeout(execCfg.timeoutMs());
            context.setDefaultNavigationTimeout(execCfg.navigationTimeoutMs());

            OpFlowContext flowContext = new OpFlowContext();
            flowContext.datasetName = dataset.name();
            report.setFlowContext(flowContext);

            OpFlowNetworkInspector networkInspector = new OpFlowNetworkInspector(flowContext);
            networkInspector.attachToContext(context);
            Page page = context.newPage();
            page.setDefaultTimeout(execCfg.timeoutMs());
            page.setDefaultNavigationTimeout(execCfg.navigationTimeoutMs());

            try {
                System.out.println("[1/7] Admin Login (New Service Orders - Existing Patient | Ordering Physician: "
                        + orderingPhysician + ")...");
                runStepWithRecovery(page, report, "Admin Login", () -> {
                    page.navigate(baseUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
                    loginWithRetry(page, baseUrl, adminUser, adminPass);
                }, () -> AuthHelper.navigateToLoginPage(page, baseUrl));

                System.out.println("[2/7] Searching & Selecting Existing Patient inside FDM -> Billing -> New Service Order (No New Registration)...");
                ExistingServicePatient selection = supplyStepWithRecovery(page, report,
                        "New Service Order Existing Patient Lookup (No Registration)", () -> {
                            if (flowContext.patientRegistered && flowContext.mriNumber != null) {
                                new com.op_flow_service_orders_utkal_dev.NewServiceOrderPage()
                                        .openExistingPatientOrder(page, flowContext.mriNumber);
                                return new ExistingServicePatient(flowContext.mriNumber,
                                        new PatientData(
                                                "Mr.",
                                                flowContext.patientFirstName != null ? flowContext.patientFirstName : "Existing",
                                                "Patient", "35", "9200000000", "Male",
                                                "existing.patient@medvista-qa.example.test"));
                            }
                            return existingSvcPage.resolveAndSelectExistingPatient(page, svcCfg, flowContext);
                        }, () -> goBackToHome(page));

                String uhid = selection.uhid();
                // patient profile captured in OpFlowContext
                report.setPatientUhid(uhid);

                System.out.println(
                        "[3/7] Selecting Physician, Adding Lab & Radiology Items, and Committing Bill for Existing Patient UHID: "
                                + uhid);
                OrderedServicePair ordered = supplyStepWithRecovery(page, report,
                        "New Service Order Billing (Lab + Radiology)", () -> {
                            if (flowContext.fdmBilled && flowContext.labOrderName != null
                                    && flowContext.radiologyOrderName != null) {
                                return new OrderedServicePair(flowContext.labOrderName, flowContext.radiologyOrderName);
                            }
                            return existingSvcPage.createBillAndCommitLabAndRadiology(page, uhid, svcCfg, flowContext);
                        }, () -> goBackToHome(page));
                report.addOrder("LAB: " + ordered.labItem());
                report.addOrder("RADIOLOGY: " + ordered.radiologyItem());
                report.setAppointmentDetails("FDM New Service Order (Existing Patient) | Ordering Physician: " + orderingPhysician);
                report.setBillingStatus("New Service Order Committed & Paid");

                System.out.println("[4/7] Logging in as " + serviceUser + " & Collecting/Dispatching Lab Sample...");
                String sampleNo = supplyStepWithRecovery(page, report,
                        "Lab Sample Collection & Dispatch (as " + serviceUser + ")", () -> {
                            if (flowContext.sampleCollected && flowContext.sampleDispatched
                                    && flowContext.sampleNumber != null) {
                                return flowContext.sampleNumber;
                            }
                            AuthHelper.navigateToLoginPage(page, baseUrl);
                            loginWithRetry(page, baseUrl, serviceUser, servicePass);
                            return sampleCollectionPage.collectAndDispatchSample(page, uhid, dataset.labOrders(),
                                    flowContext);
                        }, () -> goBackToHome(page));

                System.out.println("[5/7] Receiving Sample at Lab, Resulting & Releasing (" + sampleNo + ") as "
                        + serviceUser + "...");
                runStepWithRecovery(page, report, "Lab Sample Receipt, Resulting & Release", () -> {
                    if (flowContext.labResultReleased) {
                        return;
                    }
                    labResultingPage.receiveResultAndRelease(page, uhid, sampleNo, dataset.labOrders(), flowContext);
                }, () -> goBackToHome(page));

                System.out.println("[6/7] Conducting RIS Exam (Check-In & Mark Conducted) for Existing Patient UHID: "
                        + uhid + "...");
                runStepWithRecovery(page, report, "RIS Exam Check-In & Conduct", () -> {
                    if (flowContext.radiologyConducted) {
                        return;
                    }
                    boolean hasRisRow = risPage.hasPatientInConductQueue(page, uhid, 15_000);
                    if (!hasRisRow) {
                        String diag = "User '" + serviceUser
                                + "' has no RIS modalities assigned; switching to Admin for RIS Conduct & Reporting.";
                        System.out.println("      [Info] " + diag);
                        flowContext.applicationDefects.add(diag);
                        AuthHelper.navigateToLoginPage(page, baseUrl);
                        loginWithRetry(page, baseUrl, adminUser, adminPass);
                    }
                    risPage.conductRadiologyExam(page, uhid, dataset.radiologyOrders(), flowContext);
                }, () -> goBackToHome(page));
                report.setPharmacyShiftDetails("Sample No: " + sampleNo + " | RIS: " + ordered.radiologyItem());

                System.out.println("[7/7] Entering Radiology Report, Releasing & Verifying for Existing Patient UHID: "
                        + uhid + "...");
                runStepWithRecovery(page, report, "RIS Reporting, Release & Verification", () -> {
                    if (flowContext.radiologyReportReleased) {
                        return;
                    }
                    risPage.reportAndReleaseRadiology(page, uhid, dataset.radiologyOrders(), flowContext);
                }, () -> goBackToHome(page));

                OpFlowMasterDataResolver.assertFlowIntegrity(flowContext, networkInspector, true, true);
                System.out.println("OP Flow New Service Orders (Existing Patient) Completed Successfully for UHID: " + uhid
                        + " | Sample: " + sampleNo + " | Radiology: " + ordered.radiologyItem());
            } catch (RuntimeException ex) {
                String screenshot = captureFailureScreenshot(page);
                report.setFailure(ex.getMessage(), screenshot);
                throw ex;
            } finally {
                networkInspector.exportSanitizedReport();
                flowContext.persistStateSnapshot();
                String apiSummary = networkInspector.getStatusSummaryLine();
                report.setApiSummary(apiSummary);
                System.out.println("API Traffic Summary: " + apiSummary);
                report.writeHtmlReport();
            }
        }
    }

    private static void runStepWithRecovery(Page page, OpFlowReportGenerator report, String stepName, Runnable action,
            Runnable onRecover) {
        supplyStepWithRecovery(page, report, stepName, () -> {
            action.run();
            return null;
        }, onRecover);
    }

    private static <T> T supplyStepWithRecovery(Page page, OpFlowReportGenerator report, String stepName,
            java.util.function.Supplier<T> action, Runnable onRecover) {
        int maxAttempts = 2;
        long start = System.currentTimeMillis();
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                T result = action.get();
                long elapsed = System.currentTimeMillis() - start;
                report.addStep(stepName, "PASS", elapsed, attempt > 1 ? "Succeeded after recovery retry" : "Completed");
                return result;
            } catch (RuntimeException ex) {
                if (attempt >= maxAttempts) {
                    long elapsed = System.currentTimeMillis() - start;
                    report.addStep(stepName, "FAIL", elapsed, ex.getMessage());
                    throw ex;
                }
                System.out.println("      [Recovery] '" + stepName + "' hit error (" + ex.getClass().getSimpleName()
                        + "); retrying...");
                try {
                    AuthHelper.closePopupTabs(page);
                    AuthHelper.dismissModalOverlay(page);
                } catch (Exception ignored) {
                }
                try {
                    onRecover.run();
                } catch (Exception ignored) {
                }
            }
        }
        throw new IllegalStateException("Unreachable recovery failure for step: " + stepName);
    }

    private static void goBackToHome(Page page) {
        try {
            Locator homeLink = page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("MedVista")).first();
            if (homeLink.count() > 0 && homeLink.isVisible()) {
                homeLink.click();
                page.waitForTimeout(1_500);
            }
        } catch (Exception ignored) {
        }
    }

    private static void loginWithRetry(Page page, String baseUrl, String username, String password) {
        AuthHelper.login(page, username, password);
        Locator tokenErr = page.getByText(Pattern.compile("access_token cannot be null", Pattern.CASE_INSENSITIVE))
                .first();
        Locator invalidCredsErr = page.getByText(Pattern.compile("Invalid user credentials", Pattern.CASE_INSENSITIVE))
                .first();
        try {
            tokenErr.or(invalidCredsErr).first().waitFor(new Locator.WaitForOptions().setTimeout(2_000));
            if (invalidCredsErr.isVisible()) {
                throw new IllegalStateException("Login failed for user '" + username + "': Invalid user credentials");
            }
            System.out.println("      Login hit transient token error; reloading login page and retrying...");
            AuthHelper.navigateToLoginPage(page, baseUrl);
            AuthHelper.login(page, username, password);
        } catch (TimeoutError ignored) {
        }
        page.waitForURL(u -> !u.contains("/auth/login"));
        page.waitForTimeout(1_500);
    }

    private static String captureFailureScreenshot(Page page) {
        try {
            String dirCfg = OpFlowConfig.get("reports.dir");
            Path dir = Paths.get(dirCfg.isEmpty() ? "reports" : dirCfg, "screenshots");
            Files.createDirectories(dir);
            String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path file = dir.resolve("failure-" + ts + ".png");
            page.screenshot(new Page.ScreenshotOptions().setPath(file).setFullPage(true));
            System.err.println("Failure screenshot saved: " + file.toAbsolutePath());
            return file.toAbsolutePath().toString();
        } catch (Exception e) {
            System.err.println("Could not capture failure screenshot: " + e.getMessage());
            return "";
        }
    }
}
