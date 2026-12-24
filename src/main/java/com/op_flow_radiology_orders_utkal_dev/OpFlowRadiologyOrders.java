package com.op_flow_radiology_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowConfig;
import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowNetworkInspector;
import com.medvista.qa.opflow.OpFlowMasterDataResolver;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.ExecutionConfig;
import com.medvista.qa.opflow.OpFlowDatasets.OpFlowDataset;
import com.medvista.qa.opflow.OpFlowTestDataFactory;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitUntilState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import com.op_flow_lab_orders_utkal_dev.FdmLabBillingPage;
import com.op_flow_medication_orders_utkal_dev.AppointmentPage;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;
import com.op_flow_medication_orders_utkal_dev.PatientRegistrationPage;
import com.medvista.qa.opflow.OpFlowReportGenerator;

/**
 * End-to-End OP Flow Radiology Orders Runner:
 * Admin Login -> Express Patient Registration -> Appointment & Arrive ->
 * Doctor Radiology Orders (#PLAN_RO) -> FDM Radiology Billing ->
 * RIS Exam Check-In & Conduct -> RIS Reporting, Report Release & Verification.
 */
public class OpFlowRadiologyOrders {

    public static void main(String[] args) {
        ExecutionConfig execCfg = OpFlowDatasets.getExecutionConfig();
        OpFlowDataset dataset = OpFlowDatasets.getActiveDataset();
        String baseUrl = OpFlowConfig.getRequired("base.url");
        String adminUser = OpFlowConfig.getRequired("admin.username");
        String adminPass = OpFlowConfig.getRequired("admin.password");
        String doctorSearch = dataset.doctor().search();
        String doctorFullName = dataset.doctor().fullName();
        int doctorIndex = dataset.doctor().index();
        String doctorUser = OpFlowConfig.getRequired(dataset.doctor().usernameKey());
        String doctorPass = OpFlowConfig.getRequired(dataset.doctor().passwordKey());

        PatientRegistrationPage registrationPage = new PatientRegistrationPage();
        AppointmentPage appointmentPage = new AppointmentPage();
        RadiologyConsultationOrdersPage radOrdersPage = new RadiologyConsultationOrdersPage();
        FdmLabBillingPage fdmBillingPage = new FdmLabBillingPage();
        RisConductAndReportPage risPage = new RisConductAndReportPage();

        OpFlowTestDataFactory.PatientProfile generated = OpFlowDatasets.generateSyntheticPatient();
        PatientRegistrationPage.PatientData patient = new PatientRegistrationPage.PatientData(
                generated.title, generated.firstName, generated.lastName, generated.age,
                generated.mobile, generated.gender, generated.email);

        OpFlowReportGenerator report = new OpFlowReportGenerator();
        report.setSuiteTitle("OpFlowRadiologyOrders.main");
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
            flowContext.patientFirstName = patient.firstName;
            flowContext.patientFullName = patient.firstName + " " + patient.lastName;
            report.setFlowContext(flowContext);

            OpFlowNetworkInspector networkInspector = new OpFlowNetworkInspector(flowContext);
            networkInspector.attachToContext(context);
            Page page = context.newPage();
            page.setDefaultTimeout(execCfg.timeoutMs());
            page.setDefaultNavigationTimeout(execCfg.navigationTimeoutMs());

            try {
                System.out.println(
                        "[1/7] Navigating to application (" + dataset.name() + " | Doctor: " + doctorFullName + ")...");
                runStepWithRecovery(page, report, "Admin Login", () -> {
                    page.navigate(baseUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
                    loginWithRetry(page, baseUrl, adminUser, adminPass);
                }, () -> AuthHelper.navigateToLoginPage(page, baseUrl));

                System.out.println("[2/7] Registering patient | Age: " + patient.age + " | Gender: " + patient.gender);
                String uhid = supplyStepWithRecovery(page, report, "Patient Registration", () -> {
                    if (flowContext.patientRegistered && flowContext.mriNumber != null) {
                        return flowContext.mriNumber;
                    }
                    return registrationPage.registerPatient(page, patient);
                }, () -> goBackToHome(page));
                flowContext.recordPatient(uhid, flowContext.patientId);
                report.setPatientUhid(uhid);
                System.out.println("      Registered Patient UHID: " + uhid);

                System.out.println("[3/7] Booking today's future appointment slot & marking arrived for UHID: " + uhid);
                String apptDetails = supplyStepWithRecovery(page, report, "Appointment Booking & Mark Arrive", () -> {
                    if (flowContext.appointmentBooked && flowContext.patientArrived
                            && flowContext.appointmentDetails != null) {
                        return flowContext.appointmentDetails;
                    }
                    return appointmentPage.bookAndArriveAppointment(page, doctorSearch, doctorFullName, uhid,
                            doctorIndex);
                }, () -> goBackToHome(page));
                flowContext.appointmentDetails = apptDetails;
                report.setAppointmentDetails(apptDetails);

                System.out
                        .println("[4/7] Switching to Doctor (" + doctorFullName + ") & submitting Radiology Order...");
                String orderedRad = supplyStepWithRecovery(page, report, "Doctor Consultation & Radiology Order",
                        () -> {
                            if (flowContext.radiologyOrdered && flowContext.radiologyOrderName != null) {
                                return flowContext.radiologyOrderName;
                            }
                            AuthHelper.navigateToLoginPage(page, baseUrl);
                            loginWithRetry(page, baseUrl, doctorUser, doctorPass);
                            return radOrdersPage.createAndSubmitRadiologyOrder(page, uhid, dataset.radiologyOrders(),
                                    flowContext);
                        }, () -> goBackToHome(page));
                report.addOrder("RADIOLOGY: " + orderedRad);

                System.out.println("[5/7] Switching to Admin & billing Radiology Order in FDM...");
                runStepWithRecovery(page, report, "FDM Radiology Order Billing", () -> {
                    if (flowContext.fdmBilled) {
                        return;
                    }
                    AuthHelper.navigateToLoginPage(page, baseUrl);
                    loginWithRetry(page, baseUrl, adminUser, adminPass);
                    fdmBillingPage.billOrderedLabTests(page, uhid, flowContext);
                }, () -> goBackToHome(page));
                report.setBillingStatus("Radiology Order Billed & Committed");

                System.out.println("[6/7] Conducting RIS Exam (Check-In & Mark Conducted) for UHID: " + uhid);
                runStepWithRecovery(page, report, "RIS Exam Check-In & Conduct", () -> {
                    if (flowContext.radiologyConducted) {
                        return;
                    }
                    risPage.conductRadiologyExam(page, uhid, dataset.radiologyOrders(), flowContext);
                }, () -> goBackToHome(page));
                report.setPharmacyShiftDetails("RIS Order: " + orderedRad);

                System.out.println("[7/7] Entering Radiology Report, Releasing & Verifying for UHID: " + uhid + "...");
                runStepWithRecovery(page, report, "RIS Reporting, Release & Verification", () -> {
                    if (flowContext.radiologyReportReleased) {
                        return;
                    }
                    risPage.reportAndReleaseRadiology(page, uhid, dataset.radiologyOrders(), flowContext);
                }, () -> goBackToHome(page));

                OpFlowMasterDataResolver.assertFlowIntegrity(flowContext, networkInspector, false, true);
                System.out.println(
                        "OP Flow Radiology Orders Completed Successfully for UHID: " + uhid + " | Order: "
                                + orderedRad);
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
