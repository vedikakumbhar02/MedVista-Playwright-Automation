package com.medvista.qa.flows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.IpAdmissionApiClient;
import com.medvista.qa.api.IpBillingApiClient;
import com.medvista.qa.api.MasterDataResolver;
import com.medvista.qa.api.models.AdmissionRecord;
import com.medvista.qa.api.models.BedInfo;
import com.medvista.qa.api.models.PatientRecord;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.IpFlowConfig;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.core.ScenarioContext;
import com.medvista.qa.ui.pages.adt.AdmissionPatientSearchPage;
import com.medvista.qa.ui.pages.adt.AllAdmissionsPage;
import com.medvista.qa.ui.pages.adt.NewIpAdmissionPage;
import com.microsoft.playwright.Response;
import io.qameta.allure.Allure;

import java.util.List;

/**
 * IP Admission &amp; Bed Allocation business flow.
 */
public class IpAdmissionFlow {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final java.util.Set<String> CLAIMED_BED_CODES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static void releaseClaimedBed(String bedCode) {
        if (bedCode != null && !bedCode.isBlank()) {
            CLAIMED_BED_CODES.remove(bedCode.trim());
        }
    }

    public BedInfo findFirstVacantBedViaApi(UserRole role) {
        return findFirstVacantBedViaApi(role, IpFlowConfig.load());
    }

    public BedInfo findFirstVacantBedViaApi(UserRole role, IpFlowConfig flowConfig) {
        String preferredWard = flowConfig.getPreferredWard().toUpperCase();
        String preferredCategory = flowConfig.getPreferredBedCategory();
        try (ApiClient api = new ApiClient()) {
            new AuthApiClient(api).login(role);
            List<BedInfo> beds = new IpAdmissionApiClient(api).getVacantBeds();
            BedInfo chosen = beds.stream()
                    .filter(b -> isEligibleUnclaimedBed(b)
                            && b.getWardName().toUpperCase().contains(preferredWard))
                    .findFirst()
                    .or(() -> beds.stream()
                            .filter(b -> isEligibleUnclaimedBed(b)
                                    && preferredCategory.equalsIgnoreCase(b.getBedCategoryName()))
                            .findFirst())
                    .or(() -> beds.stream()
                            .filter(IpAdmissionFlow::isEligibleUnclaimedBed)
                            .findFirst())
                    .or(() -> beds.stream()
                            .filter(b -> b.getBedName() != null && !b.getBedName().isEmpty()
                                    && (b.getBedCode() == null || !CLAIMED_BED_CODES.contains(b.getBedCode())))
                            .findFirst())
                    .orElseThrow(() -> new IllegalStateException("No vacant (VCNT) unclaimed IP beds available for test run."));
            if (chosen.getBedCode() != null && !chosen.getBedCode().isBlank()) {
                CLAIMED_BED_CODES.add(chosen.getBedCode().trim());
            }
            return chosen;
        }
    }

    private static boolean isEligibleUnclaimedBed(BedInfo b) {
        return b.getBedName() != null && !b.getBedName().isEmpty()
                && b.getWardName() != null && !b.getWardName().isEmpty()
                && b.getRoomName() != null && !b.getRoomName().isEmpty()
                && (b.getBedCode() == null || b.getBedCode().isBlank() || !CLAIMED_BED_CODES.contains(b.getBedCode().trim()));
    }

    public AdmissionRecord admitPatientViaUi(PatientRecord patient, BedInfo bed,
                                             String physicianSearch, String physicianDisplayName) {
        return admitPatientViaUi(patient, bed, IpFlowConfig.load(), physicianSearch, physicianDisplayName);
    }

    public AdmissionRecord admitPatientViaUi(PatientRecord patient, BedInfo bed, IpFlowConfig flowConfig) {
        return admitPatientViaUi(patient, bed, flowConfig, flowConfig.getPhysicianQuery(), flowConfig.getPhysicianDisplay());
    }

    private AdmissionRecord admitPatientViaUi(PatientRecord patient, BedInfo bed, IpFlowConfig flowConfig,
                                              String physicianSearch, String physicianDisplayName) {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new IllegalStateException("Refusing IP Admission because allowMutations=false.");
        }
        return Allure.step("Admit patient " + patient.getMpi() + " to bed " + bed.getBedName(), () -> {
            AllAdmissionsPage allAdmissions = new AllAdmissionsPage(PlaywrightManager.getPage()).open();
            AdmissionPatientSearchPage searchPage = allAdmissions.clickNewAdmission();
            String query = (patient.getMpi() != null && !patient.getMpi().isEmpty())
                    ? patient.getMpi()
                    : patient.getFirstName();
            NewIpAdmissionPage newAdmission = searchPage.searchAndSelectPatient(query);

            newAdmission.selectCareSettingAndDepartment(
                    flowConfig.getCareSetting(),
                    flowConfig.getDepartment(),
                    bed.getBedCategoryName(),
                    flowConfig.getPayerType());
            newAdmission.selectBedAllotment(bed);

            String resolvedPhysicianDisplay = physicianDisplayName;
            String resolvedPhysicianQuery = physicianSearch;
            try (ApiClient api = new ApiClient()) {
                new AuthApiClient(api).login(UserRole.ADMIN);
                java.util.Optional<String> livePhy = new MasterDataResolver(api)
                        .resolveActiveAdmittingPhysician(physicianDisplayName);
                if (livePhy.isPresent()) {
                    resolvedPhysicianDisplay = livePhy.get();
                    String[] tokens = resolvedPhysicianDisplay.replaceAll("^(Dr\\.|Mr\\.|Mrs\\.|Ms\\.)\\s*", "").trim().split("\\s+");
                    if (tokens.length > 0 && !tokens[0].isBlank()) {
                        resolvedPhysicianQuery = tokens[0];
                    }
                }
            } catch (Exception ignored) {
                // UI autocomplete fallback will handle physician selection dynamically
            }
            newAdmission.assignAdmittingPhysician(resolvedPhysicianQuery, resolvedPhysicianDisplay);

            Response response = newAdmission.submitAdmissionAndExit();
            if (!response.ok()) {
                throw new IllegalStateException("IP Admission failed with HTTP " + response.status());
            }

            JsonNode root = MAPPER.readTree(response.text());
            JsonNode data = root.has("data") ? root.get("data") : root;
            AdmissionRecord admission = new AdmissionRecord();
            admission.setCareSetting(flowConfig.getCareSetting());
            admission.setPayerType(flowConfig.getPayerType());
            if (newAdmission.getSelectedDepartment() != null && !newAdmission.getSelectedDepartment().isBlank()) {
                admission.setDepartment(newAdmission.getSelectedDepartment());
            }
            if (newAdmission.getSelectedPhysician() != null && !newAdmission.getSelectedPhysician().isBlank()) {
                admission.setAdmittingPhysician(newAdmission.getSelectedPhysician());
            }
            // Sync live IDs, department, speciality, and bed metadata from admission response + live APIs
            try (ApiClient api = new ApiClient()) {
                new AuthApiClient(api).login(UserRole.ADMIN);
                MasterDataResolver resolver = new MasterDataResolver(api);
                resolver.syncAdmissionMetadata(data, admission, bed);
                IpAdmissionApiClient admApi = new IpAdmissionApiClient(api);
                JsonNode admList = admApi.getAdmittedPatients(0, 20);
                JsonNode listData = admList.has("data") ? admList.get("data") : admList;
                if (listData.isArray() && admission.getAdmissionId() != null) {
                    for (JsonNode row : listData) {
                        if (row.path("admissionId").asLong(-1L) == admission.getAdmissionId()) {
                            resolver.syncAdmissionMetadata(row, admission, bed);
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
            } catch (Exception ignored) {
                // Non-fatal; admission already completed in UI
                if (data.hasNonNull("admissionId")) {
                    admission.setAdmissionId(data.get("admissionId").asLong());
                } else if (data.hasNonNull("id")) {
                    admission.setAdmissionId(data.get("id").asLong());
                }
                if (data.hasNonNull("encounterId")) {
                    admission.setEncounterId(data.get("encounterId").asText());
                }
            }
            admission.setStatus("Admitted");
            ScenarioContext.journey().setBed(bed);
            ScenarioContext.journey().setAdmission(admission);
            return admission;
        });
    }
}
