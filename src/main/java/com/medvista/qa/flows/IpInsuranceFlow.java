package com.medvista.qa.flows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.ApiException;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.IpAdmissionApiClient;
import com.medvista.qa.api.IpBillingApiClient;
import com.medvista.qa.api.IpClinicalApiClient;
import com.medvista.qa.api.MasterDataResolver;
import com.medvista.qa.api.models.AdmissionRecord;
import com.medvista.qa.api.models.BedInfo;
import com.medvista.qa.api.models.IpJourneyState;
import com.medvista.qa.api.models.PatientRecord;
import com.medvista.qa.api.models.UserProfile;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.core.ScenarioContext;
import com.medvista.qa.data.JsonDataLoader;
import com.medvista.qa.security.CredentialProvider;
import com.medvista.qa.ui.pages.adt.AdmissionPatientSearchPage;
import com.medvista.qa.ui.pages.adt.AllAdmissionsPage;
import com.medvista.qa.ui.pages.adt.NewIpAdmissionPage;
import com.medvista.qa.ui.pages.billing.IpFinalizedBillsPage;
import com.medvista.qa.ui.pages.clinical.DischargeSignOffPage;
import com.medvista.qa.ui.pages.clinical.DischargedPatientPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.WaitForSelectorState;
import io.qameta.allure.Allure;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Standalone multi-role IP Insurance Admission -> Clinical -> Patient+Insurance Split Billing -> Final Discharge flow.
 * Kept separate from the Self Pay flow so existing Self Pay E2E classes remain untouched.
 */
public class IpInsuranceFlow {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String INSURANCE_CONFIG_RESOURCE = "testdata/ip-insurance-defaults.json";

    private final AuthFlow authFlow = new AuthFlow();
    private final PatientRegistrationFlow registrationFlow = new PatientRegistrationFlow();
    private final IpAdmissionFlow admissionFlow = new IpAdmissionFlow();
    private final NursingAndClinicalFlow clinicalFlow = new NursingAndClinicalFlow();
    private final DischargeAndBillingFlow dischargeFlow = new DischargeAndBillingFlow();

    public IpJourneyState executeInsuranceAdmissionThroughDischarge() {
        JsonNode cfg = JsonDataLoader.loadJson(INSURANCE_CONFIG_RESOURCE);
        return Allure.step("Execute Multi-Role IP Insurance Admission -> Split Billing -> Final Discharge E2E", () -> {
            // 1. Admin: Register synthetic patient & admit with Payer Type = Insurance
            authFlow.switchToRole(UserRole.ADMIN);
            PatientRecord patient = registrationFlow.registerPatientViaUi();
            BedInfo vacantBed = admissionFlow.findFirstVacantBedViaApi(UserRole.ADMIN);
            admitInsurancePatientViaUi(patient, vacantBed, cfg);

            // 2. Nurse: Acknowledge admission & verify Clinical Case Sheet
            authFlow.switchToRole(UserRole.NURSE);
            clinicalFlow.acknowledgeAndCompleteAdmissionViaApi(UserRole.NURSE);
            clinicalFlow.openPatientCaseSheetInUi(patient.getFirstName());

            // 3. Doctor: Discharge Summary + Sign-Off + Pharmacy Clearance + Clinical Discharge + Ready to Bill
            authFlow.switchToRole(UserRole.DOCTOR);
            dischargeFlow.performClinicalDischargeViaApi(UserRole.DOCTOR);
            dischargeFlow.markReadyToBillInUi(patient.getFirstName());

            // 4. Admin: Billing Queue, All 8 Dept Clearances (incl. Insurance), 10 Services, Patient+Insurance Split Auth, Finalize Invoice & Final Discharge
            authFlow.switchToRole(UserRole.ADMIN);
            dischargeFlow.verifyBillingQueueInUi(patient.getFirstName());
            completeInsuranceBillingAndFinalDischargeViaApi(UserRole.ADMIN, cfg);
            verifyInsuranceDischargedPatientInUi(patient.getFirstName(), cfg);

            return ScenarioContext.journey();
        });
    }

    private AdmissionRecord admitInsurancePatientViaUi(PatientRecord patient, BedInfo bed, JsonNode cfg) {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new IllegalStateException("Refusing IP Insurance Admission because allowMutations=false.");
        }
        JsonNode admCfg = cfg.path("admission");
        JsonNode insCfg = cfg.path("insurance");

        String careSetting = admCfg.path("careSetting").asText("IP");
        String department = admCfg.path("department").asText("General Medicine");
        String payerDisplay = admCfg.path("payerDisplayFallback").asText("Insurance");
        String physicianQuery = admCfg.path("physicianQuery").asText("Akshata");
        String physicianDisplay = admCfg.path("physicianDisplay").asText("Mrs. Akshata Dolli");

        String receiver = insCfg.path("receiver").asText("MEDI ASSIST INSURANCE TPA PVT. LTD.");
        String payer = insCfg.path("payer").asText(receiver);
        String network = insCfg.path("network").asText(receiver);
        String suffix = String.valueOf(System.currentTimeMillis() % 100000L);
        String memberId = insCfg.path("memberIdPrefix").asText("MEMQA") + suffix;
        String policyNumber = insCfg.path("policyNumberPrefix").asText("POLQA") + suffix;

        return Allure.step("Admit Insurance patient " + patient.getMpi() + " to bed " + bed.getBedName(), () -> {
            AllAdmissionsPage allAdmissions = new AllAdmissionsPage(PlaywrightManager.getPage()).open();
            AdmissionPatientSearchPage searchPage = allAdmissions.clickNewAdmission();
            String query = (patient.getMpi() != null && !patient.getMpi().isEmpty())
                    ? patient.getMpi()
                    : patient.getFirstName();
            NewIpAdmissionPage newAdmission = searchPage.searchAndSelectPatient(query);

            newAdmission.selectCareSettingAndDepartment(
                    careSetting, department, bed.getBedCategoryName(), payerDisplay);
            addPrimaryInsuranceInDialog(PlaywrightManager.getPage(), receiver, payer, network, memberId, policyNumber);
            newAdmission.selectBedAllotment(bed);

            String resolvedPhyDisplay = physicianDisplay;
            String resolvedPhyQuery = physicianQuery;
            try (ApiClient api = new ApiClient()) {
                new AuthApiClient(api).login(UserRole.ADMIN);
                java.util.Optional<String> livePhy = new MasterDataResolver(api)
                        .resolveActiveAdmittingPhysician(physicianDisplay);
                if (livePhy.isPresent()) {
                    resolvedPhyDisplay = livePhy.get();
                    String[] tokens = resolvedPhyDisplay.replaceAll("^(Dr\\.|Mr\\.|Mrs\\.|Ms\\.)\\s*", "").trim().split("\\s+");
                    if (tokens.length > 0 && !tokens[0].isBlank()) {
                        resolvedPhyQuery = tokens[0];
                    }
                }
            } catch (Exception ignored) {
                // UI autocomplete fallback handles physician selection dynamically
            }
            newAdmission.assignAdmittingPhysician(resolvedPhyQuery, resolvedPhyDisplay);

            Response response = newAdmission.submitAdmissionAndExit();
            if (!response.ok()) {
                throw new IllegalStateException("IP Insurance Admission failed with HTTP " + response.status());
            }

            JsonNode root = MAPPER.readTree(response.text());
            JsonNode data = root.has("data") ? root.get("data") : root;
            AdmissionRecord admission = new AdmissionRecord();
            admission.setCareSetting(careSetting);
            admission.setPayerType(admCfg.path("payerType").asText("Ins"));
            if (newAdmission.getSelectedDepartment() != null && !newAdmission.getSelectedDepartment().isBlank()) {
                admission.setDepartment(newAdmission.getSelectedDepartment());
            }
            if (newAdmission.getSelectedPhysician() != null && !newAdmission.getSelectedPhysician().isBlank()) {
                admission.setAdmittingPhysician(newAdmission.getSelectedPhysician());
            }

            // Refresh exact admissionId, encounterId, department, speciality, and bedCode from live APIs
            try (ApiClient api = new ApiClient()) {
                new AuthApiClient(api).login(UserRole.ADMIN);
                MasterDataResolver resolver = new MasterDataResolver(api);
                resolver.syncAdmissionMetadata(data, admission, bed);
                JsonNode list = new IpAdmissionApiClient(api).getAdmittedPatients(0, 20);
                JsonNode items = list.path("data");
                if (!items.isArray()) {
                    items = list.path("data").path("content");
                }
                if (items.isArray()) {
                    for (JsonNode item : items) {
                        if (patient.getMpi().equals(item.path("mpi").asText(""))) {
                            resolver.syncAdmissionMetadata(item, admission, bed);
                            break;
                        }
                    }
                }
                if (admission.getAdmissionId() != null) {
                    try {
                        JsonNode details = new IpBillingApiClient(api).getAdmissionDetails(admission.getAdmissionId());
                        resolver.syncAdmissionMetadata(details.has("data") ? details.get("data") : details, admission, bed);
                    } catch (Exception ignored) {
                        // Best-effort enrichment
                    }
                }
            }

            ScenarioContext.journey().setBed(bed);
            ScenarioContext.journey().setAdmission(admission);
            return admission;
        });
    }

    private void addPrimaryInsuranceInDialog(Page page, String receiver, String payer, String network,
                                             String memberId, String policyNumber) {
        Allure.step("Add Primary Insurance: " + receiver + " (Policy " + policyNumber + ")", () -> {
            Locator addNewBtn = page.locator("button:visible",
                    new Page.LocatorOptions().setHasText("Add New Insurance")).first();
            addNewBtn.waitFor();
            addNewBtn.click();

            Locator dialog = page.locator(".p-dialog:visible").first();
            dialog.waitFor();

            selectDialogDropdown(page, dialog, "receiver", receiver);
            page.waitForTimeout(400);
            selectDialogDropdown(page, dialog, "payer", payer);
            page.waitForTimeout(400);
            selectDialogDropdown(page, dialog, "network", network);
            page.waitForTimeout(400);

            dialog.locator("input[formcontrolname='memberId']").fill(memberId);
            dialog.locator("input[formcontrolname='policyNumber']").fill(policyNumber);

            Locator saveBtn = dialog.locator("button:visible",
                    new Locator.LocatorOptions().setHasText("Add Insurance")).last();
            saveBtn.click();
            dialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
            page.waitForTimeout(500);
        });
    }

    private void selectDialogDropdown(Page page, Locator dialog, String formControlName, String preferredOption) {
        dialog.locator("p-dropdown[formcontrolname='" + formControlName + "']").first().click();
        Locator panel = page.locator(".p-dropdown-panel:visible").first();
        panel.waitFor();
        Locator filter = panel.locator("input.p-dropdown-filter");
        if (filter.count() > 0 && preferredOption != null && !preferredOption.isBlank()) {
            filter.fill("");
            filter.fill(preferredOption);
        }
        boolean selected = false;
        if (preferredOption != null && !preferredOption.isBlank()) {
            Locator matched = panel.locator(".p-dropdown-item")
                    .filter(new Locator.FilterOptions().setHasText(preferredOption));
            try {
                matched.first().waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.VISIBLE).setTimeout(3_000));
                matched.first().click();
                selected = true;
            } catch (Exception ignored) {
                selected = false;
            }
        }
        if (!selected) {
            if (filter.count() > 0) {
                filter.fill("");
            }
            Locator items = panel.locator(".p-dropdown-item");
            items.first().waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.VISIBLE).setTimeout(5_000));
            int count = items.count();
            Locator chosen = items.first();
            for (int i = 0; i < count; i++) {
                String txt = items.nth(i).innerText().trim().toLowerCase();
                if (!txt.isEmpty() && !txt.startsWith("select") && !txt.startsWith("--")) {
                    chosen = items.nth(i);
                    break;
                }
            }
            chosen.click();
        }
    }

    private void completeInsuranceBillingAndFinalDischargeViaApi(UserRole adminRole, JsonNode cfg) {
        EnvironmentConfig env = ConfigManager.getInstance().environment();
        IpJourneyState state = ScenarioContext.journey();
        long admissionId = state.getAdmission().getAdmissionId();
        long corePatientId = state.getPatient().getCorePatientId();
        String encounterId = state.getAdmission().getEncounterId();

        JsonNode admCfg = cfg.path("admission");
        JsonNode insCfg = cfg.path("insurance");
        JsonNode disCfg = cfg.path("discharge");
        JsonNode bilCfg = cfg.path("billing");

        String payerType = admCfg.path("payerType").asText("Ins");
        String careSetting = admCfg.path("careSetting").asText("IP");
        String department = admCfg.path("department").asText("General Medicine");
        String specialityId = admCfg.path("specialityIdentifier").asText("Gen-Med");
        int serviceItemCount = bilCfg.path("serviceItemCount").asInt(10);
        long fallbackPbId = bilCfg.path("defaultPriceBookId").asLong(21L);
        double payerSplitRatio = insCfg.path("payerSplitRatio").asDouble(0.5);
        String approvalType = insCfg.path("approvalType").asText("PATIENT_AND_PAYER");
        boolean finalApproval = insCfg.path("finalApproval").asBoolean(true);

        List<String> depts = new ArrayList<>();
        for (JsonNode d : disCfg.path("requiredClearanceDepartments")) {
            depts.add(d.asText());
        }
        if (depts.isEmpty()) {
            depts = List.of("Lab", "Radiology", "Physiotherapy", "Haemodialysis", "OT", "Diet", "Clinical", "Insurance");
        }
        List<String> clearanceDepts = depts;

        Allure.step("Complete Insurance Clearances, Add " + serviceItemCount
                + " Services, Patient+Insurance Split Auth, Finalize Invoice & Final Discharge", () -> {
            try (ApiClient api = new ApiClient()) {
                AuthApiClient auth = new AuthApiClient(api);
                auth.login(adminRole);
                String username = CredentialProvider.getRequired(adminRole).getUsername();
                UserProfile profile = auth.getUserProfile(username);

                // 1. Show Department Clearance Tracker in browser, clear all required departments, and refresh UI
                try {
                    new com.medvista.qa.ui.pages.clinical.DischargeTrackerPage(PlaywrightManager.getPage())
                            .open()
                            .openDepartmentClearanceTab()
                            .searchPatientIfNeeded(state.getPatient().getFirstName());
                } catch (Exception ignored) {
                    // Non-fatal UI preview
                }
                IpClinicalApiClient clinicalApi = new IpClinicalApiClient(api);
                clinicalApi.completeAllRequiredDepartmentClearances(
                        admissionId, encounterId, corePatientId, profile.getCoreUserId(), username, clearanceDepts);
                state.setDepartmentCleared(true);
                try {
                    new com.medvista.qa.ui.pages.clinical.DischargeTrackerPage(PlaywrightManager.getPage())
                            .open()
                            .openDepartmentClearanceTab()
                            .searchPatientIfNeeded(state.getPatient().getFirstName());
                } catch (Exception ignored) {
                    // Non-fatal UI preview
                }

                // 2. Resolve billingPatientId + Insurance & Self-Pay priceBookIds + live admission metadata
                IpBillingApiClient billingApi = new IpBillingApiClient(api);
                JsonNode admDetailsRoot = billingApi.getAdmissionDetails(admissionId);
                JsonNode admData = admDetailsRoot.has("data") ? admDetailsRoot.get("data") : admDetailsRoot;
                if (admData.isArray() && !admData.isEmpty()) {
                    admData = admData.get(0);
                }
                new MasterDataResolver(api).syncAdmissionMetadata(admData, state.getAdmission(), state.getBed());
                String resolvedDept = (state.getAdmission().getDepartment() != null
                        && !state.getAdmission().getDepartment().isBlank())
                        ? state.getAdmission().getDepartment()
                        : department;
                String resolvedSpecId = (state.getAdmission().getSpecialityIdentifier() != null
                        && !state.getAdmission().getSpecialityIdentifier().isBlank())
                        ? state.getAdmission().getSpecialityIdentifier()
                        : specialityId;
                long billingPatientId = admData.path("patientId").asLong(0L);
                long priceBookId = admData.path("defaultPriceBookId").asLong(
                        admData.path("corePriceBookId").asLong(fallbackPbId));
                if (priceBookId <= 0L) {
                    priceBookId = fallbackPbId;
                }
                long selfPayPriceBookId = admData.path("coreSelfPayPriceBookId").asLong(fallbackPbId);
                if (selfPayPriceBookId <= 0L) {
                    selfPayPriceBookId = fallbackPbId;
                }
                if (billingPatientId <= 0L) {
                    JsonNode soCheck = billingApi.getSalesOrders(encounterId).path("data");
                    if (soCheck.isArray() && !soCheck.isEmpty()) {
                        billingPatientId = soCheck.get(0).path("patientId").asLong(0L);
                    }
                }
                state.setBillingPatientId(billingPatientId);

                // 3. Find billable Lab services totaling > minBillAmount (default > INR 10,000) & post sales order items
                double minBillAmount = bilCfg.path("minBillAmount").asDouble(10000.0);
                boolean preferExpensiveLab = bilCfg.path("preferExpensiveLabItems").asBoolean(true);
                List<String> preferredCats = new ArrayList<>();
                for (JsonNode c : bilCfg.path("preferredBillingCategories")) {
                    if (!c.asText("").isBlank()) {
                        preferredCats.add(c.asText("").trim());
                    }
                }
                if (preferredCats.isEmpty()) {
                    preferredCats = List.of("Laboratory", "PATHOLOGY CHARGES");
                }
                List<JsonNode> cheapest = findCheapestInsuranceServices(
                        api, env, admissionId, priceBookId, selfPayPriceBookId, payerType,
                        serviceItemCount, minBillAmount, preferExpensiveLab, preferredCats);
                StringBuilder svcLog = new StringBuilder();
                double totalAmount = 0.0;
                for (JsonNode s : cheapest) {
                    double amt = s.path("amount").asDouble(0.0);
                    totalAmount += amt;
                    svcLog.append(s.path("catalogueItemName").asText()).append(" (INR ").append(amt).append(")\n");
                }
                Allure.addAttachment("Added Insurance Billing Services (" + cheapest.size()
                        + " items, Total INR " + totalAmount + ")", svcLog.toString());

                String docUsername = CredentialProvider.getRequired(UserRole.DOCTOR).getUsername();
                UserProfile docProfile = auth.getUserProfile(docUsername);
                String docFullName = docProfile.getFullDisplayName() != null && !docProfile.getFullDisplayName().isBlank()
                        ? docProfile.getFullDisplayName()
                        : docUsername;

                Map<String, Object> phy = new HashMap<>();
                phy.put("coreUserId", docProfile.getCoreUserId());
                phy.put("speciality", resolvedDept);
                phy.put("specialityIdentifier", resolvedSpecId);
                phy.put("fullName", docFullName);

                List<Map<String, Object>> itemPayloads = new ArrayList<>();
                for (JsonNode svc : cheapest) {
                    Map<String, Object> row = new HashMap<>();
                    row.put("qty", 1);
                    row.put("priceBookItemId", svc.path("id").asLong());
                    row.put("isPackageItem", null);
                    row.put("isInsuranceItem", Boolean.TRUE);
                    row.put("isExclusionItem", null);
                    row.put("ambulanceType", "");
                    row.put("distance", "");
                    row.put("phyDetails", phy);
                    row.put("conductPhyDetails", phy);
                    row.put("isTangible", false);
                    row.put("catalogueItemId", svc.path("catalogueItemId").asLong());
                    itemPayloads.add(row);
                }
                Map<String, Object> soBody = new HashMap<>();
                soBody.put("payerType", payerType);
                soBody.put("admissionId", admissionId);
                soBody.put("encounterId", Long.parseLong(encounterId));
                soBody.put("patientId", billingPatientId);
                soBody.put("priceBookId", priceBookId);
                soBody.put("selfPayPriceBookId", selfPayPriceBookId);
                soBody.put("siteId", env.getSiteId());
                soBody.put("billingSource", "IPD");
                soBody.put("admissionCategory", careSetting);
                soBody.put("items", itemPayloads);
                api.postJson(env.endpointPath("salesOrderItems"), soBody);

                JsonNode salesOrders = billingApi.getSalesOrders(encounterId).path("data");
                if (!salesOrders.isArray() || salesOrders.isEmpty()) {
                    throw new IllegalStateException("No sales order returned for Insurance encounter " + encounterId);
                }
                long salesOrderId = salesOrders.get(0).path("salesOrderId").asLong(0L);
                state.setSalesOrderId(salesOrderId);

                // 4. Confirm Insurance Authorization with Patient + Insurance split
                JsonNode encInsData = api.getJson(env.endpointPath("encounterInsurance") + "?encounterId=" + encounterId).path("data");
                if (!encInsData.isArray() || encInsData.isEmpty()) {
                    throw new IllegalStateException("No encounter insurance record found for encounter " + encounterId);
                }
                long encounterInsuranceId = encInsData.get(0).path("encounterInsuranceId").asLong(
                        encInsData.get(0).path("patientInsuranceId").asLong(0L));

                double netTotal = Math.max(totalAmount, 2.0);
                double payerPayable = Math.floor(netTotal * payerSplitRatio);
                if (payerPayable < 1.0) {
                    payerPayable = 1.0;
                }
                double patientPayable = Math.max(netTotal - payerPayable, 1.0);

                long nowMs = System.currentTimeMillis();
                String suffix = String.valueOf(nowMs % 100000L);
                Map<String, Object> authBody = new HashMap<>();
                authBody.put("encounterId", Long.parseLong(encounterId));
                authBody.put("insurancePriority", "PRIMARY");
                authBody.put("patientInsuranceId", encounterInsuranceId);
                authBody.put("authNumber", "AUTHQA" + suffix);
                authBody.put("authDate", String.valueOf(nowMs));
                authBody.put("authPatientPayable", patientPayable);
                authBody.put("authPayerPayable", payerPayable);
                authBody.put("authGross", 0.0);
                authBody.put("finalApproval", finalApproval);
                authBody.put("siteId", env.getSiteId());
                authBody.put("authId", null);
                authBody.put("corePatientId", corePatientId);
                authBody.put("admissionId", admissionId);
                authBody.put("claimNumber", "CLMQA" + suffix);
                authBody.put("salesOrderId", salesOrderId);
                authBody.put("corePriceBookId", priceBookId);
                authBody.put("isUpdateGross", false);
                authBody.put("authApprovalType", approvalType);
                api.postJson(env.endpointPath("confirmInsuranceAuthorization"), authBody);

                JsonNode authVerify = api.getJson(env.endpointPath("fetchInsuranceAuthorization") + "?encounterId=" + encounterId).path("data");
                Allure.addAttachment("Insurance Patient+Payer Split Authorization",
                        "encounterInsuranceId=" + encounterInsuranceId
                                + "\napprovalType=" + approvalType
                                + "\npayerPayable=INR " + payerPayable
                                + "\npatientPayable=INR " + patientPayable
                                + "\nresponse=" + authVerify.toString());

                // 5. Generate Draft Invoice -> Finalize Invoice (payerTypeCode = Ins)
                Map<String, Object> draftEntry = buildInvoiceEntry(
                        env, admissionId, encounterId, billingPatientId, salesOrderId, priceBookId, payerType, careSetting, true, null);
                JsonNode draftResp = billingApi.generateInvoice(List.of(draftEntry));
                JsonNode draftData = draftResp.path("data");
                long invoiceId = draftData.isArray() && !draftData.isEmpty()
                        ? draftData.get(0).path("id").asLong(draftData.get(0).path("invoiceId").asLong(0L))
                        : 0L;
                if (invoiceId <= 0L) {
                    throw new IllegalStateException("Insurance draft invoice creation failed: " + draftResp);
                }

                Map<String, Object> finalEntry = buildInvoiceEntry(
                        env, admissionId, encounterId, billingPatientId, salesOrderId, priceBookId, payerType, careSetting, false, invoiceId);
                billingApi.generateInvoice(List.of(finalEntry));
                state.setInvoiceId(invoiceId);
                state.setFinanciallySettled(true);

                // Resolve generated invoice number dynamically from Finalized Bills API
                String mpi = state.getPatient().getMpi();
                try {
                    JsonNode finalizedList = billingApi.getFinalizedBills(0, 15, mpi).path("data").path("finalizedBills");
                    if (finalizedList.isArray() && !finalizedList.isEmpty()) {
                        JsonNode invRow = finalizedList.get(0);
                        String invNo = invRow.path("invoiceNumber").asText(invRow.path("invNumber").asText(""));
                        if (!invNo.isBlank()) {
                            state.setInvoiceNumber(invNo);
                        }
                    }
                } catch (Exception ignored) {
                    // Best-effort invoice number capture
                }

                // 6. Bed Ready & Final Discharge
                clinicalApi.markDischargeBedReady(admissionId, encounterId, corePatientId, profile.getCoreUserId());
                clinicalApi.completeFinalDischarge(admissionId, encounterId, corePatientId, profile.getCoreUserId());
                state.setFinalDischarged(true);
                try {
                    new com.medvista.qa.ui.pages.clinical.DischargeTrackerPage(PlaywrightManager.getPage())
                            .open()
                            .openFinalDischargeTab()
                            .searchPatientIfNeeded(state.getPatient().getFirstName());
                } catch (Exception ignored) {
                    // Non-fatal UI preview
                }
            }
        });
    }

    private List<JsonNode> findCheapestInsuranceServices(ApiClient api, EnvironmentConfig env, long admissionId,
                                                         long priceBookId, long selfPayPriceBookId,
                                                         String payerType, int count,
                                                         double minBillAmount, boolean preferExpensiveLab,
                                                         List<String> preferredCats) {
        List<JsonNode> candidates = new ArrayList<>();
        int pageNo = 0;
        int totalPages = 1;
        while (pageNo < totalPages && pageNo < 20) {
            String path = env.endpointPath("priceBookServiceItems")
                    + "?pageSize=500&pageNo=" + pageNo
                    + "&catalogueItemName=&catalogueCategoryIdentifier=&commonNameCategoryIdentifier="
                    + "&priceBookId=" + priceBookId
                    + "&isRegCharge=false"
                    + "&coreSelfPayPriceBookId=" + selfPayPriceBookId
                    + "&payerType=" + payerType
                    + "&customerBusinessId=" + env.getCustomerBusinessId()
                    + "&billingSource=IPD&isNotPackageSales=true"
                    + "&admissionId=" + admissionId;
            JsonNode data = api.getJson(path).path("data");
            JsonNode items = data.path("billItem");
            if (!items.isArray() || items.isEmpty()) {
                break;
            }
            for (JsonNode item : items) {
                double amount = item.path("amount").asDouble(0.0);
                boolean tangible = item.path("isTangible").asBoolean(false);
                String name = item.path("catalogueItemName").asText("");
                if (amount > 0.0 && !tangible && !name.isBlank() && !name.toLowerCase().contains("brought forward")) {
                    candidates.add(item);
                }
            }
            totalPages = data.path("page").path("totalPages").asInt(1);
            pageNo++;
        }
        if (candidates.isEmpty()) {
            throw new IllegalStateException("Expected at least 1 Insurance billable service, found 0");
        }
        List<JsonNode> picked = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (preferExpensiveLab || minBillAmount > 0.0) {
            List<JsonNode> labItems = new ArrayList<>();
            List<JsonNode> otherItems = new ArrayList<>();
            for (JsonNode item : candidates) {
                String cat = (item.path("catalogueCategoryName").asText("") + " "
                        + item.path("chargeGroupName").asText("")).toLowerCase();
                boolean isLab = preferredCats.stream().anyMatch(c -> cat.contains(c.toLowerCase()));
                if (isLab) {
                    labItems.add(item);
                } else {
                    otherItems.add(item);
                }
            }
            List<JsonNode> labAboveMin = new ArrayList<>();
            for (JsonNode item : labItems) {
                if (item.path("amount").asDouble(0.0) > minBillAmount) {
                    labAboveMin.add(item);
                }
            }
            labAboveMin.sort(Comparator
                    .comparingDouble((JsonNode n) -> n.path("amount").asDouble(Double.MAX_VALUE))
                    .thenComparing(n -> n.path("catalogueItemName").asText("")));
            labItems.sort(Comparator
                    .comparingDouble((JsonNode n) -> n.path("amount").asDouble(0.0)).reversed()
                    .thenComparing(n -> n.path("catalogueItemName").asText("")));
            otherItems.sort(Comparator
                    .comparingDouble((JsonNode n) -> n.path("amount").asDouble(0.0)).reversed()
                    .thenComparing(n -> n.path("catalogueItemName").asText("")));

            double runningTotal = 0.0;
            for (JsonNode item : labAboveMin) {
                if (seen.add(item.path("catalogueItemName").asText(""))) {
                    picked.add(item);
                    runningTotal += item.path("amount").asDouble(0.0);
                    if (runningTotal > minBillAmount) {
                        break;
                    }
                }
            }
            if (runningTotal <= minBillAmount) {
                for (JsonNode item : labItems) {
                    if (seen.add(item.path("catalogueItemName").asText(""))) {
                        picked.add(item);
                        runningTotal += item.path("amount").asDouble(0.0);
                        if (runningTotal > minBillAmount || picked.size() >= Math.max(count, 1)) {
                            break;
                        }
                    }
                }
            }
            if (runningTotal <= minBillAmount) {
                for (JsonNode item : otherItems) {
                    if (seen.add(item.path("catalogueItemName").asText(""))) {
                        picked.add(item);
                        runningTotal += item.path("amount").asDouble(0.0);
                        if (runningTotal > minBillAmount || picked.size() >= Math.max(count, 1)) {
                            break;
                        }
                    }
                }
            }
            return picked;
        }

        candidates.sort(Comparator
                .comparingDouble((JsonNode n) -> n.path("amount").asDouble(Double.MAX_VALUE))
                .thenComparing(n -> n.path("catalogueItemName").asText("")));
        for (JsonNode item : candidates) {
            if (seen.add(item.path("catalogueItemName").asText(""))) {
                picked.add(item);
                if (picked.size() >= count) {
                    break;
                }
            }
        }
        if (picked.isEmpty()) {
            throw new IllegalStateException("Expected at least 1 Insurance billable service, found 0");
        }
        return picked;
    }

    private static Map<String, Object> buildInvoiceEntry(EnvironmentConfig env, long admissionId, String encounterId,
                                                         long billingPatientId, long salesOrderId, long priceBookId,
                                                         String payerType, String careSetting,
                                                         boolean isDraftInvoice, Long invoiceId) {
        Map<String, Object> entry = new HashMap<>();
        entry.put("encounterId", Long.parseLong(encounterId));
        entry.put("patientId", billingPatientId);
        entry.put("salesOrderId", salesOrderId);
        entry.put("siteId", env.getSiteId());
        entry.put("shiftId", "");
        entry.put("priceBookId", priceBookId);
        entry.put("admissionId", admissionId);
        entry.put("payerTypeCode", payerType);
        entry.put("isDraftInvoice", isDraftInvoice);
        entry.put("id", invoiceId);
        entry.put("category", careSetting);
        return entry;
    }

    private void verifyInsuranceDischargedPatientInUi(String patientMatchText, JsonNode cfg) {
        String summaryFilter = cfg.path("discharge").path("dischargeSummaryFilter").asText("Final Discharge Completed");
        String invoicePrefix = cfg.path("billing").path("expectedInvoicePrefix").asText("INVS");
        Allure.step("Verify Insurance discharged patient in Discharged Patient, Discharge Summary & Final Bill queues", () -> {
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

            DischargeSignOffPage summaryQueue = new DischargeSignOffPage(PlaywrightManager.getPage())
                    .openDischargeApprovalSummary()
                    .filterDischargeApprovalSummary(summaryFilter, patientMatchText);
            summaryQueue.table().rowContaining(patientMatchText).waitFor(
                    new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(15_000));
            String summaryRowText = summaryQueue.table().rowContaining(patientMatchText).innerText();
            if (!summaryRowText.contains("Completed") || summaryRowText.contains("Pending")) {
                throw new AssertionError("Expected Completed Discharge Summary & Sign-Off for '"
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
                    : invoicePrefix;
            if (!finalBillRowText.contains(expectedToken) && !finalBillRowText.contains("INV")) {
                throw new AssertionError("Expected Insurance finalized bill with '" + expectedToken
                        + "' for '" + billMatch + "', found: " + finalBillRowText);
            }
        });
    }
}
