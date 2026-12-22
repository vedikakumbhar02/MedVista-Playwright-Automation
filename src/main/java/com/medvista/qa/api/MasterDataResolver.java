package com.medvista.qa.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.medvista.qa.api.models.AdmissionRecord;
import com.medvista.qa.api.models.BedInfo;
import com.medvista.qa.api.models.UserProfile;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.security.CredentialProvider;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Dynamically discovers live master data from MedVista APIs (admitting physicians,
 * admission speciality/department, price books, discharge types) so E2E flows keep working
 * even when master data records are renamed, recreated, or migrated across environments.
 */
public class MasterDataResolver {

    private static final Logger LOG = LogManager.getLogger(MasterDataResolver.class);

    private final ApiClient client;
    private final EnvironmentConfig env;

    public MasterDataResolver(ApiClient client) {
        this.client = client;
        this.env = ConfigManager.getInstance().environment();
    }

    /**
     * Resolves an active admitting physician's display name from live master data.
     * Preference order:
     * 1. Configured preferred physician (if present in live admitting physicians list)
     * 2. Logged-in DOCTOR role user's full display name (if present in live list)
     * 3. First active admitting physician returned by /core/user/details/{siteId}
     */
    public Optional<String> resolveActiveAdmittingPhysician(String preferredDisplay) {
        try {
            String path = "/core/user/details/" + env.getSiteId()
                    + "?customerBusinessId=" + env.getCustomerBusinessId()
                    + "&roleProperties=ADMITTING_PHYSICIAN";
            JsonNode root = client.getJson(path);
            JsonNode data = root.has("data") ? root.get("data") : root;
            List<String> names = new ArrayList<>();
            if (data.isArray()) {
                for (JsonNode user : data) {
                    String name = firstNonBlank(user, "fullDisplayName", "fullName", "name", "userName");
                    if (!name.isEmpty()) {
                        names.add(name);
                    }
                }
            }
            if (names.isEmpty()) {
                return Optional.empty();
            }
            if (preferredDisplay != null && !preferredDisplay.isBlank()) {
                for (String n : names) {
                    if (n.equalsIgnoreCase(preferredDisplay.trim())
                            || n.toLowerCase().contains(preferredDisplay.trim().toLowerCase())) {
                        return Optional.of(n);
                    }
                }
            }
            Optional<CredentialProvider.Credentials> docCreds = CredentialProvider.getOptional(UserRole.DOCTOR);
            if (docCreds.isPresent()) {
                try {
                    UserProfile docProfile = new AuthApiClient(client).getUserProfile(docCreds.get().getUsername());
                    String docName = docProfile.getFullDisplayName();
                    if (docName != null && !docName.isBlank()) {
                        for (String n : names) {
                            if (n.equalsIgnoreCase(docName.trim())
                                    || n.toLowerCase().contains(docName.trim().toLowerCase())) {
                                return Optional.of(n);
                            }
                        }
                    }
                } catch (Exception ignored) {
                    // Best-effort doctor match
                }
            }
            return Optional.of(names.get(0));
        } catch (Exception e) {
            LOG.debug("Live admitting physician lookup skipped/unavailable: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Enriches {@link AdmissionRecord} and {@link BedInfo} from live admission detail responses
     * so downstream billing/discharge APIs use the exact runtime department, speciality identifier,
     * payer type, care setting, physician, ward, room, and bed identifiers.
     */
    public void syncAdmissionMetadata(JsonNode admData, AdmissionRecord admission, BedInfo bed) {
        if (admData == null || admData.isMissingNode() || admData.isNull()) {
            return;
        }
        if (admData.isArray() && !admData.isEmpty()) {
            admData = admData.get(0);
        }
        if (admission != null) {
            if (admission.getAdmissionId() == null) {
                long id = admData.path("admissionId").asLong(admData.path("id").asLong(0L));
                if (id > 0L) {
                    admission.setAdmissionId(id);
                }
            }
            if (isBlank(admission.getEncounterId())) {
                String enc = firstNonBlank(admData, "encounterId", "encId");
                if (!enc.isEmpty()) {
                    admission.setEncounterId(enc);
                }
            }
            String dept = firstNonBlank(admData, "departmentName", "department", "speciality", "specialityName");
            if (!dept.isEmpty()) {
                admission.setDepartment(dept);
            }
            String specId = firstNonBlank(admData, "specialityIdentifier", "departmentIdentifier", "specialityCode");
            if (!specId.isEmpty()) {
                admission.setSpecialityIdentifier(specId);
            }
            String payer = firstNonBlank(admData, "payerType", "payerTypeCode");
            if (!payer.isEmpty()) {
                admission.setPayerType(payer);
            }
            String care = firstNonBlank(admData, "admissionCategoryIdentifier", "admissionCategory", "careSetting");
            if (!care.isEmpty()) {
                admission.setCareSetting(care);
            }
            String phyName = firstNonBlank(admData, "admittingPhysicianName", "physicianName", "doctorName");
            if (!phyName.isEmpty()) {
                admission.setAdmittingPhysician(phyName);
            }
            long phyId = admData.path("admittingPhysicianId").asLong(admData.path("physicianId").asLong(0L));
            if (phyId > 0L) {
                admission.setAdmittingPhysicianId(phyId);
            }
        }
        if (bed != null) {
            String bedCode = firstNonBlank(admData, "bedIdentifier", "identifierCode", "bedCode");
            if (!bedCode.isEmpty()) {
                bed.setBedCode(bedCode);
            }
            String bedName = firstNonBlank(admData, "bedName");
            if (!bedName.isEmpty()) {
                bed.setBedName(bedName);
            }
            String wardName = firstNonBlank(admData, "wardName");
            if (!wardName.isEmpty()) {
                bed.setWardName(wardName);
            }
            long wardId = admData.path("wardId").asLong(0L);
            if (wardId > 0L) {
                bed.setWardId(wardId);
            }
            long roomId = admData.path("roomId").asLong(0L);
            if (roomId > 0L) {
                bed.setRoomId(roomId);
            }
        }
    }

    /**
     * Resolves a discharge type master entry dynamically if available from live master-data APIs,
     * falling back cleanly to configured defaults when the endpoint is unavailable.
     */
    public DischargeTypeRef resolveDischargeType(int fallbackId, String fallbackName, String fallbackIdentifier) {
        List<String> candidatePaths = List.of(
                "/core/master/data/by/type?typeIdentifier=DIS-TYP&customerBusinessId=" + env.getCustomerBusinessId(),
                "/core/master/values?typeIdentifier=DIS-TYP&customerBusinessId=" + env.getCustomerBusinessId()
        );
        for (String path : candidatePaths) {
            try {
                JsonNode root = client.getJson(path);
                JsonNode items = root.has("data") ? root.get("data") : root;
                if (items.isArray() && !items.isEmpty()) {
                    JsonNode preferred = null;
                    for (JsonNode item : items) {
                        String name = firstNonBlank(item, "name", "value");
                        String code = firstNonBlank(item, "identifierCode", "code");
                        if ((fallbackName != null && name.equalsIgnoreCase(fallbackName))
                                || (fallbackIdentifier != null && code.equalsIgnoreCase(fallbackIdentifier))
                                || name.toLowerCase().contains("home")) {
                            preferred = item;
                            break;
                        }
                    }
                    JsonNode chosen = preferred != null ? preferred : items.get(0);
                    int id = chosen.path("id").asInt(fallbackId);
                    String name = firstNonBlank(chosen, "name", "value");
                    String code = firstNonBlank(chosen, "identifierCode", "code");
                    if (id > 0 && !name.isEmpty() && !code.isEmpty()) {
                        return new DischargeTypeRef(id, name, code);
                    }
                }
            } catch (Exception ignored) {
                // Endpoint may not exist on this deployment; try next or fall back to config
            }
        }
        return new DischargeTypeRef(fallbackId, fallbackName, fallbackIdentifier);
    }

    public static String firstNonBlank(JsonNode node, String... keys) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return "";
        }
        for (String key : keys) {
            JsonNode val = node.path(key);
            if (!val.isMissingNode() && !val.isNull()) {
                String text = val.asText("").trim();
                if (!text.isEmpty() && !"null".equalsIgnoreCase(text)) {
                    return text;
                }
            }
        }
        return "";
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public static final class DischargeTypeRef {
        private final int id;
        private final String name;
        private final String identifierCode;

        public DischargeTypeRef(int id, String name, String identifierCode) {
            this.id = id;
            this.name = name;
            this.identifierCode = identifierCode;
        }

        public int getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public String getIdentifierCode() {
            return identifierCode;
        }
    }
}
