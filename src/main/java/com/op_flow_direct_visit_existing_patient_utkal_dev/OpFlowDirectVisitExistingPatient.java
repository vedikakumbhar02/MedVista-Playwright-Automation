package com.op_flow_direct_visit_existing_patient_utkal_dev;

import com.medvista.qa.opflow.OpFlowConfig;
import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowNetworkInspector;
import com.medvista.qa.opflow.OpFlowMasterDataResolver;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.DirectVisitExistingPatientDataset;
import com.medvista.qa.opflow.OpFlowDatasets.ExecutionConfig;
import com.medvista.qa.opflow.OpFlowDatasets.OpFlowDataset;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitUntilState;
import com.op_flow_direct_visit_existing_patient_utkal_dev.ExistingPatientDirectVisitPage.ExistingPatientSelection;
import com.op_flow_direct_visit_utkal_dev.MultiOrderConsultationPage;
import com.op_flow_direct_visit_utkal_dev.MultiOrderConsultationPage.MultiOrderResult;
import com.op_flow_lab_orders_utkal_dev.FdmLabBillingPage;
import com.op_flow_lab_orders_utkal_dev.LabResultingPage;
import com.op_flow_lab_orders_utkal_dev.SampleCollectionPage;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;
import com.op_flow_medication_orders_utkal_dev.PatientRegistrationPage;
import com.op_flow_medication_orders_utkal_dev.PharmacyPage;
import com.medvista.qa.opflow.OpFlowReportGenerator;
import com.op_flow_radiology_orders_utkal_dev.RisConductAndReportPage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * End-to-End OP Flow Direct Visit (Existing Patient) Runner:
 * 1. Admin Login
 * 2. Resolve Existing Patient on Direct Visit screen (NO new Express Patient
 * Registration)
 * 3. Direct Visit (Cardiology -> Dr. Akash Doctor) -> Save -> Mark Arrive (&
 * Pay fee if pending)
 * 4. Login as configured Cardiologist -> Place Lab (#PLAN_LO) + Medication (#PLAN_MO) +
 * Radiology (#PLAN_RO) Orders together
 * 5. Admin Login -> FDM Appointment List Bill Now (Lab + Radiology)
 * 6. Admin OP Pharmacy Screening & Dispensing (Medication)
 * 7. Admin Lab Flow (Sample Collection -> Dispatch -> Receipt -> Result Entry
 * -> Release -> Verified)
 * 8. Admin Radiology Flow (RIS Check-In -> Conduct -> Reporting -> Release ->
 * Verified)
 */
public class OpFlowDirectVisitExistingPatient {

    public static void main(String[] args) {
        ExecutionConfig execCfg = OpFlowDatasets.getExecutionConfig();
        OpFlowDataset dataset = OpFlowDatasets.getActiveDataset();
        DirectVisitExistingPatientDataset dvCfg = dataset.directVisitExistingPatient();
        String baseUrl = OpFlowConfig.getRequired("base.url");
        String adminUser = OpFlowConfig.getRequired("admin.username");
        String adminPass = OpFlowConfig.getRequired("admin.password");
        String doctorUser = OpFlowConfig.getRequired(dvCfg.usernameKey());
        String doctorPass = OpFlowConfig.getRequired(dvCfg.passwordKey());

        ExistingPatientDirectVisitPage existingDvPage = new ExistingPatientDirectVisitPage();
        MultiOrderConsultationPage multiOrderPage = new MultiOrderConsultationPage();
        FdmLabBillingPage fdmLabBillingPage = new FdmLabBillingPage();
        PharmacyPage pharmacyPage = new PharmacyPage();
        SampleCollectionPage sampleCollectionPage = new SampleCollectionPage();
        LabResultingPage labResultingPage = new LabResultingPage();
        RisConductAndReportPage risPage = new RisConductAndReportPage();

        OpFlowReportGenerator report = new OpFlowReportGenerator();
        report.setSuiteTitle("OpFlowDirectVisitExistingPatient.main");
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

            Set<String> excludedMeds = new LinkedHashSet<>();

            try {
                System.out.println("[1/8] Admin Login (Direct Visit - Existing Patient | Doctor: "
                        + dvCfg.doctorFullName() + ")...");
                runStepWithRecovery(page, report, "Admin Login", () -> {
                    page.navigate(baseUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
                    loginWithRetry(page, baseUrl, adminUser, adminPass);
                }, () -> AuthHelper.navigateToLoginPage(page, baseUrl));

                System.out.println("[2/8] Selecting Existing Patient (No New Registration)...");
                ExistingPatientSelection selection = supplyStepWithRecovery(page, report,
                        "Existing Patient Lookup (No Registration)", () -> {
                            if (flowContext.patientRegistered && flowContext.mriNumber != null) {
                                return new ExistingPatientSelection(flowContext.mriNumber,
                                        new PatientRegistrationPage.PatientData(
                                                "Mr.",
                                                flowContext.patientFirstName != null ? flowContext.patientFirstName
                                                        : "Existing",
                                                "Patient", "35", "9200000000", "Male",
                                                "existing.patient@medvista-qa.example.test"));
                            }
                            return existingDvPage.resolveExistingPatient(page, dvCfg, flowContext);
                        }, () -> goBackToHome(page));

                String uhid = selection.uhid();
                flowContext.recordPatient(uhid, flowContext.patientId);
                // patient profile captured in OpFlowContext
                report.setPatientUhid(uhid);
                System.out.println("      Using Existing Patient UHID: " + uhid);

                System.out.println("[3/8] Direct Visit (Cardiology -> " + dvCfg.doctorFullName()
                        + ") & Mark Arrive for Existing Patient...");
                String dvSummary = supplyStepWithRecovery(page, report,
                        "Direct Visit & Mark Arrive (Existing Patient)", () -> {
                            if (flowContext.patientArrived && flowContext.appointmentDetails != null) {
                                return flowContext.appointmentDetails;
                            }
                            return existingDvPage.createDirectVisitAndMarkArrive(page, uhid, dvCfg, flowContext);
                        }, () -> goBackToHome(page));
                report.setAppointmentDetails(dvSummary);

                System.out.println("[4/8] Logging in as " + doctorUser
                        + " & placing Lab + Medication + Radiology Orders...");
                MultiOrderResult orders = supplyStepWithRecovery(page, report,
                        "Doctor Akash Consultation (Lab + Med + Radiology Orders)", () -> {
                            if (flowContext.labOrdered && flowContext.medicationOrdered
                                    && flowContext.radiologyOrdered) {
                                return new MultiOrderResult(flowContext.labOrderName, flowContext.selectedMedication,
                                        flowContext.radiologyOrderName);
                            }
                            AuthHelper.navigateToLoginPage(page, baseUrl);
                            loginWithRetry(page, baseUrl, doctorUser, doctorPass);
                            return multiOrderPage.placeAllConsultationOrders(page, uhid, dataset, excludedMeds,
                                    flowContext);
                        }, () -> goBackToHome(page));
                report.addOrder("LAB: " + orders.labOrder());
                report.addOrder("MED: " + orders.medicationOrder());
                report.addOrder("RADIOLOGY: " + orders.radiologyOrder());

                System.out.println("[5/8] Switching to Admin & billing Lab + Radiology Orders in FDM...");
                runStepWithRecovery(page, report, "Admin Login & FDM Order Billing", () -> {
                    if (flowContext.fdmBilled) {
                        return;
                    }
                    AuthHelper.navigateToLoginPage(page, baseUrl);
                    loginWithRetry(page, baseUrl, adminUser, adminPass);
                    fdmLabBillingPage.billOrderedLabTests(page, uhid, flowContext);
                }, () -> goBackToHome(page));
                report.setBillingStatus("Lab + Radiology Billed in FDM");

                System.out.println("[6/8] Step 1 (Admin) — OP Pharmacy Screening & Dispensing...");
                runStepWithRecovery(page, report, "OP Pharmacy Screening & Dispensing", () -> {
                    if (flowContext.pharmacyBilled) {
                        return;
                    }
                    OpFlowMasterDataResolver.discoverActivePharmacyShift(page, adminUser, flowContext);
                    String shiftDetails = pharmacyPage.openPharmacyAndStartShift(page, adminPass, dataset.pharmacy());
                    PharmacyPage.ScreeningOutcome outcome = pharmacyPage.dispenseAndBillPrescriptionWithOutcome(page,
                            uhid, flowContext);
                    report.setPharmacyShiftDetails(shiftDetails + " (" + outcome + ")");
                    if (outcome == PharmacyPage.ScreeningOutcome.DISPENSED) {
                        report.setBillingStatus("Pharmacy + FDM Billed");
                    } else if (outcome == PharmacyPage.ScreeningOutcome.ALL_MEDS_RED) {
                        flowContext.applicationDefects.add("Selected medication '" + orders.medicationOrder()
                                + "' had no available stock (red) in OP PHARMACY.");
                    } else {
                        flowContext.applicationDefects
                                .add("Patient " + uhid + " ePrescription was not listed in OP PHARMACY Screening.");
                    }
                }, () -> goBackToHome(page));

                System.out.println(
                        "[7/8] Step 2 (Admin) — Lab Flow (Sample Collection -> Receipt -> Resulting -> Release)...");
                String sampleNo = supplyStepWithRecovery(page, report, "Lab Sample Collection & Dispatch", () -> {
                    if (flowContext.sampleCollected && flowContext.sampleDispatched
                            && flowContext.sampleNumber != null) {
                        return flowContext.sampleNumber;
                    }
                    goBackToHome(page);
                    return sampleCollectionPage.collectAndDispatchSample(page, uhid, dataset.labOrders(), flowContext);
                }, () -> goBackToHome(page));

                runStepWithRecovery(page, report, "Lab Sample Receipt, Resulting & Release", () -> {
                    if (flowContext.labResultReleased) {
                        return;
                    }
                    goBackToHome(page);
                    labResultingPage.receiveResultAndRelease(page, uhid, sampleNo, dataset.labOrders(), flowContext);
                }, () -> goBackToHome(page));

                System.out.println(
                        "[8/8] Step 3 (Admin) — Radiology Flow (RIS Conduct -> Reporting -> Release -> Verified)...");
                runStepWithRecovery(page, report, "RIS Exam Conduct & Report Release", () -> {
                    if (!flowContext.radiologyConducted) {
                        goBackToHome(page);
                        risPage.conductRadiologyExam(page, uhid, dataset.radiologyOrders(), flowContext);
                    }
                    if (!flowContext.radiologyReportReleased) {
                        risPage.reportAndReleaseRadiology(page, uhid, dataset.radiologyOrders(), flowContext);
                    }
                }, () -> goBackToHome(page));

                OpFlowMasterDataResolver.assertFlowIntegrity(flowContext, networkInspector, true, true);
                System.out.println("OP Flow Direct Visit (Existing Patient) Completed Successfully for UHID: " + uhid
                        + " | Sample: " + sampleNo
                        + " | Med: " + orders.medicationOrder()
                        + " | Rad: " + orders.radiologyOrder());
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
