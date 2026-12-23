package com.op_flow_medication_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowReportGenerator;

import com.medvista.qa.opflow.OpFlowConfig;
import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowNetworkInspector;
import com.medvista.qa.opflow.OpFlowMasterDataResolver;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.ExecutionConfig;
import com.medvista.qa.opflow.OpFlowDatasets.OpFlowDataset;
import com.medvista.qa.opflow.OpFlowTestDataFactory;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.WaitUntilState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class OpFLow {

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
        ConsultationOrdersPage ordersPage = new ConsultationOrdersPage();
        PharmacyPage pharmacyPage = new PharmacyPage();
        FdmBillingPage fdmBillingPage = new FdmBillingPage();

        OpFlowTestDataFactory.PatientProfile generated = OpFlowDatasets.generateSyntheticPatient();
        PatientRegistrationPage.PatientData patient = new PatientRegistrationPage.PatientData(
                generated.title, generated.firstName, generated.lastName, generated.age,
                generated.mobile, generated.gender, generated.email);

        OpFlowReportGenerator report = new OpFlowReportGenerator();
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
                // 1. Open Application & Admin Login
                System.out.println(
                        "[1/6] Navigating to application (" + dataset.name() + " | Doctor: " + doctorFullName + ")...");
                runStepWithRecovery(page, report, "Admin Login", () -> {
                    page.navigate(baseUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
                    loginWithRetry(page, baseUrl, adminUser, adminPass);
                }, () -> AuthHelper.navigateToLoginPage(page, baseUrl));

                // 2. Patient Registration Class
                System.out.println("[2/6] Registering patient | Age: " + patient.age + " | Gender: " + patient.gender);
                String uhid = supplyStepWithRecovery(page, report, "Patient Registration",
                        () -> registrationPage.registerPatient(page, patient),
                        () -> goBackToHome(page));
                flowContext.recordPatient(uhid, flowContext.patientId);
                report.setPatientUhid(uhid);
                System.out.println("      Registered Patient UHID: " + uhid);

                // 3. Appointment Class (today's date only + future slot + billing + mark
                // arrive)
                System.out.println("[3/6] Booking today's future appointment slot & marking arrived for UHID: " + uhid);
                String apptDetails = supplyStepWithRecovery(page, report, "Appointment Booking & Mark Arrive",
                        () -> appointmentPage.bookAndArriveAppointment(page, doctorSearch, doctorFullName, uhid,
                                doctorIndex),
                        () -> goBackToHome(page));
                report.setAppointmentDetails(apptDetails);

                // 4 & 5. Doctor Medication Order + OP Pharmacy Screening/Dispense (retry with
                // another medication if red; proceed to FDM Billing if patient is absent from
                // Pharmacy Screening)
                java.util.Set<String> redMeds = new java.util.HashSet<>();
                boolean pharmacyDoneOrSkipped = false;
                boolean dispensed = false;
                for (int medAttempt = 1; medAttempt <= 3 && !pharmacyDoneOrSkipped; medAttempt++) {
                    final int attemptNo = medAttempt;
                    String selectedMed = supplyStepWithRecovery(page, report,
                            "Doctor Medication Order (attempt " + attemptNo + ")", () -> {
                                System.out.println("[4/6] Switching to login page as " + doctorFullName
                                        + " & submitting medication order (attempt " + attemptNo + ")...");
                                AuthHelper.navigateToLoginPage(page, baseUrl);
                                loginWithRetry(page, baseUrl, doctorUser, doctorPass);
                                return ordersPage.createAndSubmitMedicationOrder(page, uhid, redMeds,
                                        dataset.consultation());
                            }, () -> goBackToHome(page));
                    report.addOrder(selectedMed);
                    System.out.println("      Submitted Medication Order: " + selectedMed + " for UHID: " + uhid);

                    long pharmStart = System.currentTimeMillis();
                    PharmacyPage.ScreeningOutcome outcome = supplyStepWithRecovery(page, report,
                            "OP Pharmacy Screening & Billing (attempt " + attemptNo + ")", () -> {
                                System.out.println("[5/6] Switching to Admin for OP Pharmacy flow...");
                                AuthHelper.navigateToLoginPage(page, baseUrl);
                                loginWithRetry(page, baseUrl, adminUser, adminPass);
                                OpFlowMasterDataResolver.discoverActivePharmacyShift(page, adminUser, flowContext);
                                String shiftDetails = pharmacyPage.openPharmacyAndStartShift(page, adminPass,
                                        dataset.pharmacy());
                                report.setPharmacyShiftDetails(shiftDetails);
                                return pharmacyPage.dispenseAndBillPrescriptionWithOutcome(page, uhid, flowContext);
                            }, () -> goBackToHome(page));
                    long pharmElapsed = System.currentTimeMillis() - pharmStart;
                    if (outcome == PharmacyPage.ScreeningOutcome.DISPENSED) {
                        dispensed = true;
                        pharmacyDoneOrSkipped = true;
                    } else if (outcome == PharmacyPage.ScreeningOutcome.PATIENT_NOT_FOUND) {
                        report.addStep("OP Pharmacy Screening Fallback", "SKIPPED", pharmElapsed,
                                "Patient " + uhid
                                        + " not found in Pharmacy Screening after name search; proceeding to FDM Final Billing");
                        pharmacyDoneOrSkipped = true;
                    } else {
                        redMeds.add(selectedMed);
                        report.addOrder(selectedMed + " (RED - skipped)");
                    }
                }
                if (!pharmacyDoneOrSkipped) {
                    throw new IllegalStateException(
                            "Ordered medications were red/unavailable after 3 attempts for UHID: " + uhid);
                }
                report.setBillingStatus(dispensed ? "Pharmacy Billed" : "Pharmacy Skipped -> FDM Billing");

                // 6. FDM Finalize Bill Class
                System.out.println("[6/6] Finalizing Appointment List bill in FDM...");
                runStepWithRecovery(page, report, "FDM Finalize Bill",
                        () -> fdmBillingPage.finalizeAppointmentBill(page, uhid, dataset.fdmBilling()),
                        () -> goBackToHome(page));
                report.setBillingStatus(dispensed ? "Pharmacy + FDM Finalized" : "FDM Finalized (Pharmacy Skipped)");

                OpFlowMasterDataResolver.assertFlowIntegrity(flowContext, networkInspector, false, false);
                System.out.println("OP + Pharmacy Flow Completed Successfully for UHID: " + uhid);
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
                        + "); stepping back one step and retrying...");
                try {
                    AuthHelper.closePopupTabs(page);
                    AuthHelper.dismissModalOverlay(page);
                    if (!page.url().contains("#/home") && !page.url().contains("#/auth/login")) {
                        page.goBack();
                        page.waitForTimeout(1_500);
                        if (page.url().contains("#/auth/login")) {
                            page.goForward();
                            page.waitForTimeout(1_500);
                        }
                    }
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
            Locator homeLink = page.getByRole(com.microsoft.playwright.options.AriaRole.LINK,
                    new Page.GetByRoleOptions().setName("MedVista")).first();
            if (homeLink.count() > 0 && homeLink.isVisible()) {
                homeLink.click();
                page.waitForTimeout(1_500);
            }
        } catch (Exception ignored) {
        }
    }

    private static void loginWithRetry(Page page, String baseUrl, String username, String password) {
        AuthHelper.login(page, username, password);
        Locator tokenErr = page.getByText(java.util.regex.Pattern.compile("access_token cannot be null",
                java.util.regex.Pattern.CASE_INSENSITIVE)).first();
        Locator invalidCredsErr = page.getByText(
                java.util.regex.Pattern.compile("Invalid user credentials", java.util.regex.Pattern.CASE_INSENSITIVE))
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
            // Normal login succeeded without error
        }
    }

    private static String captureFailureScreenshot(Page page) {
        try {
            Path dir = Paths.get("C:\\Users\\khatk\\IdeaProjects\\Op-Flow\\reports\\screenshots");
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
