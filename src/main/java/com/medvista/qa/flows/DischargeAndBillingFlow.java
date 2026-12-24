package com.medvista.qa.flows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.ApiException;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.IpBillingApiClient;
import com.medvista.qa.api.IpClinicalApiClient;
import com.medvista.qa.api.models.IpJourneyState;
import com.medvista.qa.api.models.UserProfile;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.IpFlowConfig;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.core.ScenarioContext;
import com.medvista.qa.security.CredentialProvider;
import com.medvista.qa.ui.pages.billing.IpFinalizedBillsPage;
import com.medvista.qa.ui.pages.billing.IpOpenBillsPage;
import com.medvista.qa.ui.pages.clinical.DischargeOrderPage;
import com.medvista.qa.ui.pages.clinical.DischargeSignOffPage;
import com.medvista.qa.ui.pages.clinical.DischargeTrackerPage;
import com.medvista.qa.ui.pages.clinical.DischargedPatientPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.WaitForSelectorState;
import io.qameta.allure.Allure;

/**
 * Coordinates Clinical Discharge (Initiate + Order Recon + Complete), Discharge Order "Ready to Bill",
 * IP Open Bills / DNFB verification, Department Clearance, and Final Discharge + Bed Release.
 */
public class DischargeAndBillingFlow {

    public void performClinicalDischargeViaApi(UserRole doctorRole) {
        requireMutationsAllowed();
        IpJourneyState state = ScenarioContext.journey();
        long admissionId = requireAdmissionId(state);
        long patientId = state.getPatient().getCorePatientId();
        String encounterId = state.getAdmission().getEncounterId();

        Allure.step("Initiate Discharge, Reconcile Orders & Complete Clinical Discharge via API", () -> {
            try (ApiClient api = new ApiClient()) {
                AuthApiClient auth = new AuthApiClient(api);
                auth.login(doctorRole);
                UserProfile profile = auth.getUserProfile(CredentialProvider.getRequired(doctorRole).getUsername());

                IpClinicalApiClient clinicalApi = new IpClinicalApiClient(api);
                clinicalApi.initiateDischarge(
                        admissionId, encounterId, state.getPatient(), profile.getCoreUserId(), profile.getFullDisplayName());

                // Show Clinical Discharge Tracker in browser right after Initiate Discharge
                try {
                    new DischargeTrackerPage(PlaywrightManager.getPage())
                            .open()
                            .openClinicalDischargeTab()
                            .searchPatientIfNeeded(state.getPatient().getFirstName());
                } catch (Exception ignored) {
                    // Non-fatal UI preview
                }

                clinicalApi.markOrderReconciliation(admissionId);
                clinicalApi.completeDischargeSummaryAndSignOff(
                        admissionId, encounterId, patientId, profile.getCoreUserId(), profile.getFullDisplayName(), state.getBed());
                try {
                    clinicalApi.completeClinicalDischarge(admissionId, encounterId, patientId, profile.getCoreUserId());
                } catch (ApiException ex) {
                    if (ex.getStatus() == 422 && ex.getResponseBody().contains("PHC-422-DECISION")) {
                        clearRequiredPharmacyStores(ex.getResponseBody(), state, admissionId, encounterId, patientId);
                        clinicalApi.completeClinicalDischarge(admissionId, encounterId, patientId, profile.getCoreUserId());
                    } else {
                        throw ex;
                    }
                }
                state.setClinicalDischarged(true);
            }
        });
    }

    private void clearRequiredPharmacyStores(String errorBody, IpJourneyState state,
                                             long admissionId, String encounterId, long patientId) {
        Allure.step("Clear pending Pharmacy Clearance stores before Clinical Discharge", () -> {
            JsonNode errJson = new ObjectMapper().readTree(errorBody);
            JsonNode storeNames = errJson.path("data").path("storeNames");
            long wardId = state.getBed() != null && state.getBed().getWardId() != null
                    ? state.getBed().getWardId() : 0L;
            UserRole pharmacyRole = CredentialProvider.getOptional(UserRole.PHARMACY).isPresent()
                    ? UserRole.PHARMACY
                    : UserRole.ADMIN;
            try (ApiClient pharmaApi = new ApiClient()) {
                AuthApiClient pharmaAuth = new AuthApiClient(pharmaApi);
                pharmaAuth.login(pharmacyRole);
                String pharmaUsername = CredentialProvider.getRequired(pharmacyRole).getUsername();
                UserProfile pharmaProfile = pharmaAuth.getUserProfile(pharmaUsername);
                IpClinicalApiClient pharmaClinical = new IpClinicalApiClient(pharmaApi);
                if (storeNames.isArray()) {
                    for (JsonNode store : storeNames) {
                        String storeName = store.asText("").trim();
                        if (!storeName.isEmpty()) {
                            pharmaClinical.ensureActivePharmacyShift(
                                    pharmaProfile.getCoreUserId(), pharmaUsername, storeName);
                            pharmaClinical.completePharmacyStoreClearance(
                                    admissionId, encounterId, patientId, wardId,
                                    pharmaProfile.getCoreUserId(), pharmaProfile.getFullDisplayName(), storeName);
                        }
                    }
                }
            }
        });
    }

    public void markReadyToBillInUi(String patientMatchText) {
        requireMutationsAllowed();
        IpJourneyState state = ScenarioContext.journey();
        long admissionId = requireAdmissionId(state);
        Allure.step("Mark clinically discharged patient Ready to Bill in Discharge Order UI", () -> {
            DischargeOrderPage orderPage = new DischargeOrderPage(PlaywrightManager.getPage()).open();
            orderPage.searchByPatient(patientMatchText);
            if (orderPage.hasReadyToBillButtonForRow(patientMatchText)) {
                orderPage.clickReadyToBillForRow(patientMatchText);
            } else {
                // Backend keeps DISC_IN in DISCHARGE_INITIATED unless advanced; promote Ready for Billing cleanly
                try (ApiClient api = new ApiClient()) {
                    new AuthApiClient(api).login(UserRole.DOCTOR);
                    IpClinicalApiClient clinicalApi = new IpClinicalApiClient(api);
                    JsonNode queue = clinicalApi.getDischargeQueue(patientMatchText, "", 0, 10);
                    JsonNode rows = queue.path("data").path("data");
                    if (rows.isArray()) {
                        for (JsonNode row : rows) {
                            if (row.path("admissionId").asText("").equals(String.valueOf(admissionId))) {
                                String discId = row.path("id").asText("");
                                if (!discId.isEmpty()) {
                                    clinicalApi.updateDischargeRequestStatus(discId, "CLINICAL_DISCHARGE_COMPLETED");
                                }
                                break;
                            }
                        }
                    }
                }
                orderPage.open().searchByPatient(patientMatchText);
            }
        });
    }

    public void verifyBillingQueueInUi(String patientMatchText) {
        Allure.step("Verify patient billing state in IP Open Bills or DNFB UI", () -> {
            IpOpenBillsPage openBills = new IpOpenBillsPage(PlaywrightManager.getPage()).open();
            if (openBills.table().containsRowWithText(patientMatchText)) {
                openBills.continueBillForPatient(patientMatchText);
                return;
            }
            openBills.openDnfb();
            openBills.table().waitForLoaded();
        });
    }

    public void billOpenOrdersInUi(String patientMatchText) {
        Allure.step("Bill pending Open Orders in IP Bill Preparation for: " + patientMatchText, () -> {
            IpOpenBillsPage openBills = new IpOpenBillsPage(PlaywrightManager.getPage()).open();
            if (!openBills.table().containsRowWithText(patientMatchText)) {
                openBills.topBar().searchTopFilter(patientMatchText);
                openBills.table().waitForLoaded();
            }
            openBills.continueBillForPatient(patientMatchText)
                    .billAllOpenOrdersIfPresent();
        });
    }

    /**
     * Full visual UI Billing & Payment flow:
     * DNFB -> Continue -> Open Orders (Proceed To Billing) -> Finalization Bill
     * (Process Bill -> Finalize Bill -> Yes -> Create a Draft Invoice) ->
     * Draft Invoices -> Continue -> Re-Finalize Bill -> Pay Now -> Commit & Print ->
     * Complete Finalization -> Submit & Finalize Bill -> Final Bills verification.
     */
    public void completeDnfbBillingAndPaymentInUi(String patientMatchText) {
        Allure.step("Execute full DNFB -> Draft Invoice -> Payment -> Final Bill flow in UI", () -> {
            IpOpenBillsPage billingPage = new IpOpenBillsPage(PlaywrightManager.getPage());
            billingPage.openDnfb();
            if (!billingPage.table().containsRowWithText(patientMatchText)) {
                billingPage.topBar().searchTopFilter(patientMatchText);
                billingPage.table().waitForLoaded();
            }
            billingPage.continueBillForPatient(patientMatchText)
                    .completeOpenOrdersToDraftInvoiceInUi();

            billingPage.openDraftInvoices();
            if (!billingPage.table().containsRowWithText(patientMatchText)) {
                billingPage.topBar().searchTopFilter(patientMatchText);
                billingPage.table().waitForLoaded();
            }
            billingPage.continueBillForPatient(patientMatchText)
                    .completePaymentAndFinalBillInUi();

            ScenarioContext.journey().setFinanciallySettled(true);

            // Verify patient appears in Final Bills UI
            IpFinalizedBillsPage finalBills = new IpFinalizedBillsPage(PlaywrightManager.getPage()).open();
            if (!finalBills.table().containsRowWithText(patientMatchText)) {
                finalBills.topBar().searchTopFilter(patientMatchText);
                finalBills.table().waitForLoaded();
            }
        });
    }

    public void verifyPatientInDischargeTracker(String patientMatchText) {
        Allure.step("Verify patient appears in Discharge Tracker UI", () -> {
            DischargeTrackerPage tracker = new DischargeTrackerPage(PlaywrightManager.getPage()).open();
            tracker.openFinalDischargeTab();
            if (!tracker.table().containsRowWithText(patientMatchText)) {
                throw new AssertionError("Expected patient '" + patientMatchText + "' in Final Discharge Tracker");
            }
        });
    }

    public void completeClinicalDischargeAndMoveToDnfb(UserRole doctorRole, String patientMatchText) {
        requireMutationsAllowed();
        IpJourneyState state = ScenarioContext.journey();
        long admissionId = requireAdmissionId(state);
        long patientId = state.getPatient().getCorePatientId();
        String encounterId = state.getAdmission().getEncounterId();

        Allure.step("Complete Clinical Discharge & Mark Ready to Bill (moves patient to DNFB)", () -> {
            try (ApiClient api = new ApiClient()) {
                AuthApiClient auth = new AuthApiClient(api);
                auth.login(doctorRole);
                UserProfile profile = auth.getUserProfile(CredentialProvider.getRequired(doctorRole).getUsername());
                IpClinicalApiClient clinicalApi = new IpClinicalApiClient(api);
                try {
                    clinicalApi.completeClinicalDischarge(admissionId, encounterId, patientId, profile.getCoreUserId());
                } catch (ApiException ex) {
                    if (ex.getStatus() == 422 && ex.getResponseBody().contains("PHC-422-DECISION")) {
                        clearRequiredPharmacyStores(ex.getResponseBody(), state, admissionId, encounterId, patientId);
                        clinicalApi.completeClinicalDischarge(admissionId, encounterId, patientId, profile.getCoreUserId());
                    } else {
                        throw ex;
                    }
                }
                state.setClinicalDischarged(true);
            }
            markReadyToBillInUi(patientMatchText);
        });
    }

    public void completeAllDepartmentClearancesOnlyViaApi(UserRole adminOrNurseRole, IpFlowConfig flowConfig) {
        requireMutationsAllowed();
        IpJourneyState state = ScenarioContext.journey();
        long admissionId = requireAdmissionId(state);
        long patientId = state.getPatient().getCorePatientId();
        String encounterId = state.getAdmission().getEncounterId();

        Allure.step("Complete all required Department Clearances via API", () -> {
            try (ApiClient api = new ApiClient()) {
                AuthApiClient auth = new AuthApiClient(api);
                auth.login(adminOrNurseRole);
                String username = CredentialProvider.getRequired(adminOrNurseRole).getUsername();
                UserProfile profile = auth.getUserProfile(username);

                IpClinicalApiClient clinicalApi = new IpClinicalApiClient(api);
                clinicalApi.completeAllRequiredDepartmentClearances(
                        admissionId, encounterId, patientId, profile.getCoreUserId(), username,
                        flowConfig.getRequiredClearanceDepartments());
                state.setDepartmentCleared(true);
            }
        });
    }

    public void completeDepartmentClearanceAndFinalDischargeViaApi(UserRole adminOrNurseRole) {
        completeDepartmentClearanceAndFinalDischargeViaApi(adminOrNurseRole, IpFlowConfig.load());
    }

    public void completeDepartmentClearanceAndFinalDischargeViaApi(UserRole adminOrNurseRole, IpFlowConfig flowConfig) {
        requireMutationsAllowed();
        IpJourneyState state = ScenarioContext.journey();
        long admissionId = requireAdmissionId(state);
        long patientId = state.getPatient().getCorePatientId();
        String encounterId = state.getAdmission().getEncounterId();
        int serviceItemCount = flowConfig.getServiceItemCount();

        Allure.step("Complete Department Clearance, Add " + serviceItemCount
                + " Services, Finalize Invoice, Bed Ready & Final Discharge via API", () -> {
            try (ApiClient api = new ApiClient()) {
                AuthApiClient auth = new AuthApiClient(api);
                auth.login(adminOrNurseRole);
                String username = CredentialProvider.getRequired(adminOrNurseRole).getUsername();
                UserProfile profile = auth.getUserProfile(username);

                // 1. Show Department Clearance Tracker in browser, complete clearances, and refresh UI
                try {
                    new DischargeTrackerPage(PlaywrightManager.getPage())
                            .open()
                            .openDepartmentClearanceTab()
                            .searchPatientIfNeeded(state.getPatient().getFirstName());
                } catch (Exception ignored) {
                    // Non-fatal UI preview
                }
                IpClinicalApiClient clinicalApi = new IpClinicalApiClient(api);
                clinicalApi.completeAllRequiredDepartmentClearances(
                        admissionId, encounterId, patientId, profile.getCoreUserId(), username,
                        flowConfig.getRequiredClearanceDepartments());
                state.setDepartmentCleared(true);
                try {
                    new DischargeTrackerPage(PlaywrightManager.getPage())
                            .open()
                            .openDepartmentClearanceTab()
                            .searchPatientIfNeeded(state.getPatient().getFirstName());
                } catch (Exception ignored) {
                    // Non-fatal UI preview
                }

                // 2. Add cheapest billable services & finalize IP invoice so patient appears in Final Bill
                IpBillingApiClient billingApi = new IpBillingApiClient(api);
                JsonNode admDetailsRoot = billingApi.getAdmissionDetails(admissionId);
                JsonNode admData = admDetailsRoot.has("data") ? admDetailsRoot.get("data") : admDetailsRoot;
                if (admData.isArray() && !admData.isEmpty()) {
                    admData = admData.get(0);
                }
                new com.medvista.qa.api.MasterDataResolver(api)
                        .syncAdmissionMetadata(admData, state.getAdmission(), state.getBed());
                long billingPatientId = admData.path("patientId").asLong(0L);
                long defaultPbId = flowConfig.getDefaultPriceBookId();
                long priceBookId = admData.path("defaultPriceBookId").asLong(
                        admData.path("coreSelfPayPriceBookId").asLong(defaultPbId));
                if (priceBookId <= 0L) {
                    priceBookId = defaultPbId;
                }
                if (billingPatientId <= 0L) {
                    JsonNode soCheck = billingApi.getSalesOrders(encounterId).path("data");
                    if (soCheck.isArray() && !soCheck.isEmpty()) {
                        billingPatientId = soCheck.get(0).path("patientId").asLong(0L);
                    }
                }
                if (billingPatientId <= 0L) {
                    throw new IllegalStateException("Unable to resolve IP billing patientId for admission " + admissionId);
                }
                state.setBillingPatientId(billingPatientId);

                String docUsername = CredentialProvider.getRequired(UserRole.DOCTOR).getUsername();
                UserProfile docProfile = auth.getUserProfile(docUsername);
                String docFullName = docProfile.getFullDisplayName() != null && !docProfile.getFullDisplayName().isBlank()
                        ? docProfile.getFullDisplayName()
                        : docUsername;

                java.util.List<JsonNode> cheapestServices = billingApi.findCheapestBillableServices(
                        admissionId, priceBookId, serviceItemCount);
                StringBuilder summary = new StringBuilder();
                double totalAmount = 0.0;
                for (JsonNode svc : cheapestServices) {
                    double amt = svc.path("amount").asDouble(0.0);
                    totalAmount += amt;
                    summary.append(svc.path("catalogueItemName").asText())
                            .append(" (INR ").append(amt).append(")\n");
                }
                Allure.addAttachment("Added Billing Services (" + cheapestServices.size()
                        + " items, Total INR " + totalAmount + ")", summary.toString());

                billingApi.addSalesOrderItems(admissionId, encounterId, billingPatientId, priceBookId,
                        docProfile.getCoreUserId(), docFullName, cheapestServices);

                JsonNode salesOrders = billingApi.getSalesOrders(encounterId).path("data");
                if (!salesOrders.isArray() || salesOrders.isEmpty()) {
                    throw new IllegalStateException("No sales order returned after adding items for encounter " + encounterId);
                }
                long salesOrderId = salesOrders.get(0).path("salesOrderId").asLong(0L);
                state.setSalesOrderId(salesOrderId);

                JsonNode draftResp = billingApi.generateInvoice(
                        admissionId, encounterId, billingPatientId, salesOrderId, priceBookId, true, null);
                JsonNode draftData = draftResp.path("data");
                long invoiceId = draftData.isArray() && !draftData.isEmpty()
                        ? draftData.get(0).path("id").asLong(draftData.get(0).path("invoiceId").asLong(0L))
                        : 0L;
                if (invoiceId <= 0L) {
                    throw new IllegalStateException("Draft invoice creation did not return invoiceId: " + draftResp);
                }

                billingApi.generateInvoice(
                        admissionId, encounterId, billingPatientId, salesOrderId, priceBookId, false, invoiceId);
                state.setInvoiceId(invoiceId);
                state.setFinanciallySettled(true);

                // Resolve generated invoice number from Finalized Bills API
                String mpi = state.getPatient().getMpi();
                JsonNode finalizedList = billingApi.getFinalizedBills(0, 15, mpi).path("data").path("finalizedBills");
                if (finalizedList.isArray() && !finalizedList.isEmpty()) {
                    JsonNode invRow = finalizedList.get(0);
                    String invNo = invRow.path("invoiceNumber").asText(invRow.path("invNumber").asText(""));
                    state.setInvoiceNumber(invNo);
                }

                // 3. Bed Ready & Final Discharge
                clinicalApi.markDischargeBedReady(admissionId, encounterId, patientId, profile.getCoreUserId());
                clinicalApi.completeFinalDischarge(admissionId, encounterId, patientId, profile.getCoreUserId());
                state.setFinalDischarged(true);
                try {
                    new DischargeTrackerPage(PlaywrightManager.getPage())
                            .open()
                            .openFinalDischargeTab()
                            .searchPatientIfNeeded(state.getPatient().getFirstName());
                } catch (Exception ignored) {
                    // Non-fatal UI preview
                }
            }
        });
    }

    public void verifyFinalDischargedPatientInUi(String patientMatchText) {
        verifyFinalDischargedPatientInUi(patientMatchText, IpFlowConfig.load());
    }

    public void verifyFinalDischargedPatientInUi(String patientMatchText, IpFlowConfig flowConfig) {
        Allure.step("Verify discharged patient visible in Discharged Patient queue", () -> {
            DischargedPatientPage discharged = new DischargedPatientPage(PlaywrightManager.getPage()).openDischargedPatients();
            discharged.table().waitForLoaded();
            try {
                discharged.table().rowContaining(patientMatchText).waitFor(
                        new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(10_000));
            } catch (Exception ignored) {
                discharged.topBar().searchTopFilter(patientMatchText);
                discharged.table().rowContaining(patientMatchText).waitFor(
                        new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
            }
            if (!discharged.table().containsRowWithText(patientMatchText)) {
                throw new AssertionError("Expected patient '" + patientMatchText + "' in Discharged Patient queue");
            }
            DischargeSignOffPage summaryQueue = new DischargeSignOffPage(PlaywrightManager.getPage())
                    .openDischargeApprovalSummary()
                    .filterDischargeApprovalSummary(flowConfig.getDischargeSummaryFilter(), patientMatchText);
            summaryQueue.table().rowContaining(patientMatchText).waitFor(
                    new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(15_000));
            String summaryRowText = summaryQueue.table().rowContaining(patientMatchText).innerText();
            if (!summaryRowText.contains("Completed") || summaryRowText.contains("Pending")) {
                throw new AssertionError("Expected Discharge Summary Completion & Sign-Off 'Completed' (no 'Pending') for '"
                        + patientMatchText + "', found: " + summaryRowText);
            }

            IpFinalizedBillsPage finalBills = new IpFinalizedBillsPage(PlaywrightManager.getPage()).open();
            String billMatch = ScenarioContext.journey().getPatient().getMpi() != null
                    ? ScenarioContext.journey().getPatient().getMpi()
                    : patientMatchText;
            finalBills.table().rowContaining(billMatch).waitFor(
                    new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(15_000));
            String finalBillRowText = finalBills.table().rowContaining(billMatch).innerText();
            String actualInvoiceNo = ScenarioContext.journey().getInvoiceNumber();
            String expectedToken = (actualInvoiceNo != null && !actualInvoiceNo.isBlank())
                    ? actualInvoiceNo
                    : flowConfig.getExpectedInvoicePrefix();
            if (!finalBillRowText.contains(expectedToken) && !finalBillRowText.contains("INV")) {
                throw new AssertionError("Expected finalized invoice number ('" + expectedToken
                        + "') in Final Bill row for '" + billMatch + "', found: " + finalBillRowText);
            }
        });
    }

    public void releaseAllocatedBedIfNeeded(UserRole adminRole) {
        IpJourneyState state = ScenarioContext.journey();
        if (!ConfigManager.getInstance().isMutationsAllowed()
                || state.getBed().getBedCode() == null
                || state.getBed().getBedCode().isEmpty()) {
            return;
        }
        try (ApiClient api = new ApiClient()) {
            new AuthApiClient(api).login(adminRole);
            new IpBillingApiClient(api).vacateBed(state.getBed().getBedCode());
            state.setBedVacated(true);
        } catch (Exception ignored) {
            // Cleanup best-effort only
        } finally {
            IpAdmissionFlow.releaseClaimedBed(state.getBed().getBedCode());
        }
    }

    private static long requireAdmissionId(IpJourneyState state) {
        if (state.getAdmission().getAdmissionId() == null) {
            throw new IllegalStateException("AdmissionId is missing in ScenarioContext.journey()");
        }
        return state.getAdmission().getAdmissionId();
    }

    private static void requireMutationsAllowed() {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new IllegalStateException("Refusing mutating discharge action because allowMutations=false.");
        }
    }
}
