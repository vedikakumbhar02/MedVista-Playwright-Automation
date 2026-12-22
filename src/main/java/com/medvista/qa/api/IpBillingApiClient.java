package com.medvista.qa.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;

import java.util.List;
import java.util.Map;

/**
 * IP Billing &amp; Settlement microservice client (/ipd/*).
 */
public class IpBillingApiClient {

    private final ApiClient client;
    private final EnvironmentConfig env;

    public IpBillingApiClient(ApiClient client) {
        this.client = client;
        this.env = ConfigManager.getInstance().environment();
    }

    public JsonNode getOpenBills(int pageNo, int pageSize) {
        java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        java.time.LocalDateTime now = java.time.LocalDateTime.now(java.time.ZoneOffset.UTC);
        String fromDate = java.net.URLEncoder.encode(now.minusDays(7).format(fmt), java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        String toDate = java.net.URLEncoder.encode(now.format(fmt), java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        String path = env.endpointPath("openBillsList")
                + "?siteId=" + env.getSiteId()
                + "&customerBusinessId=" + env.getCustomerBusinessId()
                + "&physicianId="
                + "&patientNameMpi="
                + "&gender="
                + "&admitType=IP"
                + "&admitStatus=Admitted"
                + "&admissionCategoryIdentifier=%27IP%27"
                + "&isGetAll=false"
                + "&fromDate=" + fromDate
                + "&toDate=" + toDate
                + "&pageNo=" + pageNo
                + "&pageSize=" + pageSize;
        return client.getJson(path);
    }

    public JsonNode getAdmissionDetails(long admissionId) {
        String path = env.endpointPath("openBillsList").replace("/admission/list", "/admission/" + admissionId + "/details");
        return client.getJson(path);
    }

    public JsonNode getSalesOrders(String encounterId) {
        return client.getJson(env.endpointPath("salesOrders") + "?encounterId=" + encounterId);
    }

    public JsonNode getBillProcess(long admissionId, String encounterId, long billingPatientId, long salesOrderId) {
        String path = env.endpointPath("billProcessGet")
                + "?admissionId=" + admissionId
                + "&encounterId=" + encounterId
                + "&patientId=" + billingPatientId
                + "&salesOrderId=" + salesOrderId
                + "&isPrebill=false&payerType=SP&isFinalized=false";
        return client.getJson(path);
    }

    public JsonNode getFinalizedBills(int pageNo, int pageSize) {
        return getFinalizedBills(pageNo, pageSize, "");
    }

    public JsonNode getFinalizedBills(int pageNo, int pageSize, String patientMpi) {
        String mpiParam = patientMpi == null ? "" : java.net.URLEncoder.encode(patientMpi, java.nio.charset.StandardCharsets.UTF_8);
        String path = env.endpointPath("finalizedBills")
                + "?pageSize=" + pageSize
                + "&pageNo=" + pageNo
                + "&sortBy=id"
                + "&customerBusinessId=" + env.getCustomerBusinessId()
                + "&siteId=" + env.getSiteId()
                + "&admStatus=%27IP-J-ST-F%27,%27IPJS-CDC%27"
                + "&admitType=%27IP%27,%27DC%27,%27ER%27"
                + "&fromDate=&toDate=&patientMpi=" + mpiParam + "&invNumber=&encNumber=&roomId=&payerType=&bedCategory=&admissionType=";
        return client.getJson(path);
    }

    public List<JsonNode> findCheapestBillableServices(long admissionId, long priceBookId, int count) {
        com.medvista.qa.config.IpFlowConfig flowCfg = com.medvista.qa.config.IpFlowConfig.load();
        List<String> excluded = flowCfg.getExcludeItemKeywords();
        List<JsonNode> candidates = new java.util.ArrayList<>();
        int pageNo = 0;
        int totalPages = 1;
        while (pageNo < totalPages && pageNo < 20) {
            String path = env.endpointPath("priceBookServiceItems")
                    + "?pageSize=500&pageNo=" + pageNo
                    + "&catalogueItemName=&catalogueCategoryIdentifier=&commonNameCategoryIdentifier="
                    + "&priceBookId=" + priceBookId
                    + "&isRegCharge=false"
                    + "&coreSelfPayPriceBookId=" + priceBookId
                    + "&payerType=" + flowCfg.getPayerType()
                    + "&customerBusinessId=" + env.getCustomerBusinessId()
                    + "&billingSource=IPD&isNotPackageSales=true"
                    + "&admissionId=" + admissionId;
            JsonNode root = client.getJson(path);
            JsonNode data = root.path("data");
            JsonNode items = data.path("billItem");
            if (!items.isArray() || items.isEmpty()) {
                break;
            }
            for (JsonNode item : items) {
                double amount = item.path("amount").asDouble(0.0);
                boolean tangible = item.path("isTangible").asBoolean(false);
                String name = item.path("catalogueItemName").asText("");
                String lowerName = name.toLowerCase();
                boolean isExcluded = excluded.stream().anyMatch(kw -> lowerName.contains(kw.toLowerCase()));
                if (amount > 0.0 && !tangible && !name.isBlank() && !isExcluded) {
                    candidates.add(item);
                }
            }
            totalPages = data.path("page").path("totalPages").asInt(1);
            pageNo++;
        }
        if (candidates.isEmpty()) {
            throw new IllegalStateException("Expected at least 1 billable service in priceBook "
                    + priceBookId + ", found 0");
        }

        double minBillAmount = flowCfg.getMinBillAmount();
        boolean preferExpensiveLab = flowCfg.isPreferExpensiveLabItems();
        List<String> preferredCats = flowCfg.getPreferredBillingCategories();

        List<JsonNode> picked = new java.util.ArrayList<>();
        java.util.Set<String> seenNames = new java.util.HashSet<>();
        if (preferExpensiveLab || minBillAmount > 0.0) {
            List<JsonNode> labItems = new java.util.ArrayList<>();
            List<JsonNode> otherItems = new java.util.ArrayList<>();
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
            // Prefer an expensive Lab item just above minBillAmount (realistic > ₹10,000 Lab bill);
            // otherwise sum the most expensive Lab items (then fallback services) until total > minBillAmount.
            List<JsonNode> labAboveMin = new java.util.ArrayList<>();
            for (JsonNode item : labItems) {
                if (item.path("amount").asDouble(0.0) > minBillAmount) {
                    labAboveMin.add(item);
                }
            }
            labAboveMin.sort(java.util.Comparator
                    .comparingDouble((JsonNode n) -> n.path("amount").asDouble(Double.MAX_VALUE))
                    .thenComparing(n -> n.path("catalogueItemName").asText("")));
            labItems.sort(java.util.Comparator
                    .comparingDouble((JsonNode n) -> n.path("amount").asDouble(0.0)).reversed()
                    .thenComparing(n -> n.path("catalogueItemName").asText("")));
            otherItems.sort(java.util.Comparator
                    .comparingDouble((JsonNode n) -> n.path("amount").asDouble(0.0)).reversed()
                    .thenComparing(n -> n.path("catalogueItemName").asText("")));

            double runningTotal = 0.0;
            for (JsonNode item : labAboveMin) {
                String name = item.path("catalogueItemName").asText("");
                if (seenNames.add(name)) {
                    picked.add(item);
                    runningTotal += item.path("amount").asDouble(0.0);
                    if (runningTotal > minBillAmount) {
                        break;
                    }
                }
            }
            if (runningTotal <= minBillAmount) {
                for (JsonNode item : labItems) {
                    String name = item.path("catalogueItemName").asText("");
                    if (seenNames.add(name)) {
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
                    String name = item.path("catalogueItemName").asText("");
                    if (seenNames.add(name)) {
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

        candidates.sort(java.util.Comparator
                .comparingDouble((JsonNode n) -> n.path("amount").asDouble(Double.MAX_VALUE))
                .thenComparing(n -> n.path("catalogueItemName").asText("")));
        for (JsonNode item : candidates) {
            String name = item.path("catalogueItemName").asText("");
            if (seenNames.add(name)) {
                picked.add(item);
                if (picked.size() >= count) {
                    break;
                }
            }
        }
        if (picked.isEmpty()) {
            throw new IllegalStateException("Expected at least 1 billable service in priceBook "
                    + priceBookId + ", found 0");
        }
        if (picked.size() < count) {
            org.apache.logging.log4j.LogManager.getLogger(IpBillingApiClient.class)
                    .warn("Requested {} billable services in priceBook {}, using all {} available.",
                            count, priceBookId, picked.size());
        }
        return picked;
    }

    public JsonNode addSalesOrderItems(long admissionId, String encounterId, long billingPatientId, long priceBookId,
                                       long physicianUserId, String physicianFullName, List<JsonNode> serviceItems) {
        requireMutationsAllowed();
        com.medvista.qa.config.IpFlowConfig flowCfg = com.medvista.qa.config.IpFlowConfig.load();
        com.medvista.qa.api.models.AdmissionRecord adm = com.medvista.qa.core.ScenarioContext.journey().getAdmission();
        String department = (adm != null && adm.getDepartment() != null && !adm.getDepartment().isBlank())
                ? adm.getDepartment()
                : flowCfg.getDepartment();
        String specialityId = (adm != null && adm.getSpecialityIdentifier() != null && !adm.getSpecialityIdentifier().isBlank())
                ? adm.getSpecialityIdentifier()
                : flowCfg.getSpecialityIdentifier();
        String payerType = (adm != null && adm.getPayerType() != null && !adm.getPayerType().isBlank())
                ? adm.getPayerType()
                : flowCfg.getPayerType();
        String careSetting = (adm != null && adm.getCareSetting() != null && !adm.getCareSetting().isBlank())
                ? adm.getCareSetting()
                : flowCfg.getCareSetting();

        Map<String, Object> phy = new java.util.HashMap<>();
        phy.put("coreUserId", physicianUserId);
        phy.put("speciality", department);
        phy.put("specialityIdentifier", specialityId);
        phy.put("fullName", physicianFullName);

        List<Map<String, Object>> itemPayloads = new java.util.ArrayList<>();
        for (JsonNode svc : serviceItems) {
            Map<String, Object> row = new java.util.HashMap<>();
            row.put("qty", 1);
            row.put("priceBookItemId", svc.path("id").asLong());
            row.put("isPackageItem", null);
            row.put("isInsuranceItem", null);
            row.put("isExclusionItem", null);
            row.put("ambulanceType", "");
            row.put("distance", "");
            row.put("phyDetails", phy);
            row.put("conductPhyDetails", phy);
            row.put("isTangible", false);
            row.put("catalogueItemId", svc.path("catalogueItemId").asLong());
            itemPayloads.add(row);
        }

        Map<String, Object> body = new java.util.HashMap<>();
        body.put("payerType", payerType);
        body.put("admissionId", admissionId);
        body.put("encounterId", Long.parseLong(encounterId));
        body.put("patientId", billingPatientId);
        body.put("priceBookId", priceBookId);
        body.put("selfPayPriceBookId", priceBookId);
        body.put("siteId", env.getSiteId());
        body.put("billingSource", "IPD");
        body.put("admissionCategory", careSetting);
        body.put("items", itemPayloads);
        return client.postJson(env.endpointPath("salesOrderItems"), body);
    }

    public JsonNode generateInvoice(long admissionId, String encounterId, long billingPatientId,
                                    long salesOrderId, long priceBookId, boolean isDraftInvoice, Long invoiceId) {
        requireMutationsAllowed();
        com.medvista.qa.config.IpFlowConfig flowCfg = com.medvista.qa.config.IpFlowConfig.load();
        com.medvista.qa.api.models.AdmissionRecord adm = com.medvista.qa.core.ScenarioContext.journey().getAdmission();
        String payerType = (adm != null && adm.getPayerType() != null && !adm.getPayerType().isBlank())
                ? adm.getPayerType()
                : flowCfg.getPayerType();
        String careSetting = (adm != null && adm.getCareSetting() != null && !adm.getCareSetting().isBlank())
                ? adm.getCareSetting()
                : flowCfg.getCareSetting();
        Map<String, Object> entry = new java.util.HashMap<>();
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
        return generateInvoice(List.of(entry));
    }

    public JsonNode generateInvoice(List<Map<String, Object>> payload) {
        requireMutationsAllowed();
        return client.postJson(env.endpointPath("generateInvoice"), payload);
    }

    public JsonNode confirmPayment(Map<String, Object> payload) {
        requireMutationsAllowed();
        return client.postJson(env.endpointPath("confirmPayment"), payload);
    }

    public JsonNode vacateBed(String bedCode) {
        requireMutationsAllowed();
        String path = env.endpointPath("updateBedStatus")
                + "?statusIdentifier=VCNT"
                + "&bedIdentifier=" + bedCode
                + "&siteId=" + env.getSiteId();
        return client.putJson(path, Map.of());
    }

    private void requireMutationsAllowed() {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new IllegalStateException("Refusing mutating billing API call because allowMutations=false.");
        }
    }
}
