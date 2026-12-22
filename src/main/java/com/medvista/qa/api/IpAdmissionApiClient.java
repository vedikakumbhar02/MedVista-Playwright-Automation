package com.medvista.qa.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.medvista.qa.api.models.BedInfo;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * IP Admission, Ward &amp; Bed microservice client (/ipd/* and /core/get/vacant/bed/List).
 */
public class IpAdmissionApiClient {

    private final ApiClient client;
    private final EnvironmentConfig env;

    public IpAdmissionApiClient(ApiClient client) {
        this.client = client;
        this.env = ConfigManager.getInstance().environment();
    }

    public JsonNode getBedCategories() {
        return client.getJson(env.endpointPath("bedCategories")
                + "?siteId=" + env.getSiteId()
                + "&admissionCategoryIdentifier=IP");
    }

    public JsonNode getWards() {
        return client.getJson(env.endpointPath("wards")
                + "?customerBusinessId=" + env.getCustomerBusinessId());
    }

    public List<BedInfo> getVacantBeds() {
        Map<Long, JsonNode> wardsByLocationId = new java.util.HashMap<>();
        Map<Long, JsonNode> wardsById = new java.util.HashMap<>();
        try {
            JsonNode wardsRoot = getWards();
            JsonNode wardsData = wardsRoot.has("data") ? wardsRoot.get("data") : wardsRoot;
            if (wardsData.isArray()) {
                for (JsonNode w : wardsData) {
                    long id = w.path("id").asLong(0L);
                    long locId = w.path("mdmHisLocationId").asLong(0L);
                    if (id > 0L) {
                        wardsById.put(id, w);
                    }
                    if (locId > 0L) {
                        wardsByLocationId.put(locId, w);
                    }
                }
            }
        } catch (Exception ignored) {
            // Best-effort ward name enrichment from /ipd/ward/details
        }

        String path = env.endpointPath("vacantBeds")
                + "?siteId=" + env.getSiteId()
                + "&customerBussinessId=" + env.getCustomerBusinessId()
                + "&identifierCode=VCNT";
        JsonNode root = client.getJson(path);
        JsonNode data = root.has("data") ? root.get("data") : root;
        List<BedInfo> beds = new ArrayList<>();
        if (data.isArray()) {
            for (JsonNode n : data) {
                BedInfo bed = new BedInfo();
                bed.setBedId(n.path("bedId").asLong(n.path("id").asLong(0L)));
                bed.setBedLocationId(n.path("bedLocationId").asLong(0L));
                bed.setBedCode(firstNonBlank(n, "bedIdentifier", "identifierCode", "bedCode"));
                bed.setBedName(firstNonBlank(n, "bedName", "name"));
                long rawWardId = n.path("wardId").asLong(0L);
                JsonNode wardNode = wardsByLocationId.getOrDefault(rawWardId, wardsById.get(rawWardId));
                bed.setWardId(wardNode != null ? wardNode.path("id").asLong(rawWardId) : rawWardId);
                bed.setWardCode(firstNonBlank(n, "wardIdentifierCode"));
                String wardName = firstNonBlank(n, "wardName", "ward");
                if (wardName.isEmpty() && wardNode != null) {
                    wardName = firstNonBlank(wardNode, "name", "wardName");
                }
                bed.setWardName(wardName);
                bed.setRoomId(n.path("roomId").asLong(0L));
                bed.setRoomCode(firstNonBlank(n, "roomIdentifierCode", "roomCode"));
                bed.setRoomName(firstNonBlank(n, "roomName"));
                bed.setBedCategoryIdentifier(firstNonBlank(n, "bedCategoryIdentifier"));
                bed.setBedCategoryName(firstNonBlank(n, "bedCategory", "bedCategoryName"));
                bed.setStatus(firstNonBlank(n, "status", "bedStatusIdentifier"));
                if (bed.getStatus().isEmpty()) {
                    bed.setStatus("VCNT");
                }
                beds.add(bed);
            }
        }
        return beds;
    }

    private static String firstNonBlank(JsonNode node, String... keys) {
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

    public JsonNode getAdmittedPatients(int pageNo, int pageSize) {
        java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        java.time.LocalDateTime now = java.time.LocalDateTime.now(java.time.ZoneOffset.UTC);
        String fromDate = java.net.URLEncoder.encode(now.minusDays(7).format(fmt), java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        String toDate = java.net.URLEncoder.encode(now.format(fmt), java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        String path = env.endpointPath("allAdmittedPatients")
                + "?pageNo=" + pageNo + "&pageSize=" + pageSize
                + "&sortBy=id"
                + "&fromDate=" + fromDate
                + "&toDate=" + toDate
                + "&admissionCategoryIdentifier=%27IP%27,%27DC%27,%27ER%27"
                + "&isGetAll=false"
                + "&siteId=" + env.getSiteId();
        return client.getJson(path);
    }

    public JsonNode markAdmissionProcessComplete(long admissionId, long encounterId) {
        requireMutationsAllowed();
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("admissionId", admissionId);
        body.put("encounterId", encounterId);
        body.put("admissionStatus", "ADMIT");
        body.put("ippatientJourneyStatus", "IP-J-ST-ADM");
        body.put("encounterStatus", null);
        return client.postJson(env.endpointPath("markAdmissionComplete"), body);
    }

    private void requireMutationsAllowed() {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new IllegalStateException("Refusing mutating IP admission API call because allowMutations=false.");
        }
    }
}
