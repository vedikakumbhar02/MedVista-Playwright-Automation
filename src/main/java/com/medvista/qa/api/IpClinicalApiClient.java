package com.medvista.qa.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.medvista.qa.api.models.BedInfo;
import com.medvista.qa.api.models.PatientRecord;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * IP Clinical Station &amp; Discharge workflow microservice client (/ipd-clinical/*).
 */
public class IpClinicalApiClient {

    private final ApiClient client;
    private final EnvironmentConfig env;
    private MasterDataResolver.DischargeTypeRef cachedDischargeType;

    public IpClinicalApiClient(ApiClient client) {
        this.client = client;
        this.env = ConfigManager.getInstance().environment();
    }

    private MasterDataResolver.DischargeTypeRef resolveDischargeType() {
        if (cachedDischargeType == null) {
            com.medvista.qa.config.IpFlowConfig flowCfg = com.medvista.qa.config.IpFlowConfig.load();
            cachedDischargeType = new MasterDataResolver(client).resolveDischargeType(
                    flowCfg.getDischargeTypeId(),
                    flowCfg.getDischargeTypeName(),
                    flowCfg.getDischargeTypeIdentifier());
        }
        return cachedDischargeType;
    }

    public JsonNode getDashboardList(String admitStatus, int pageNo, int pageSize) {
        String path = env.endpointPath("clinicalDashboardList")
                + "?siteId=" + env.getSiteId()
                + "&customerBussinessId=" + env.getCustomerBusinessId()
                + "&admitStatus=" + admitStatus
                + "&pageNo=" + pageNo
                + "&pageSize=" + pageSize;
        return client.getJson(path);
    }

    public JsonNode getDischargeQueue(String status, int pageNo, int pageSize) {
        return getDischargeQueue("", status, pageNo, pageSize);
    }

    public JsonNode getDischargeQueue(String patientName, String status, int pageNo, int pageSize) {
        String encodedName = java.net.URLEncoder.encode(
                patientName != null ? patientName : "", java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        String path = env.endpointPath("dischargeCaseSheetList")
                + "?patientName=" + encodedName
                + "&gender=&physicianId=0"
                + "&customerBusinessId=" + env.getCustomerBusinessId()
                + "&siteId=" + env.getSiteId()
                + "&eventIdentifier=DISC_IN"
                + "&status=" + status
                + "&pageNo=" + pageNo
                + "&pageSize=" + pageSize;
        return client.getJson(path);
    }

    public JsonNode updateDischargeRequestStatus(String dischargeRequestId, String currentStatus) {
        requireMutationsAllowed();
        String path = env.endpointPath("updateDischargeStatus") + dischargeRequestId + "/" + currentStatus;
        return client.putJson(path, Map.of());
    }

    public JsonNode getDischargeDetails(long admissionId, long patientId, String eventIdentifier) {
        String path = env.endpointPath("dischargeCaseSheetDetails")
                + "?admissionId=" + admissionId
                + "&patientId=" + patientId
                + "&eventIdentifier=" + eventIdentifier;
        return client.getJson(path);
    }

    public JsonNode updateAdmissionStatus(long admissionId, BedInfo bed, String username, long userId, boolean finalAdmit) {
        requireMutationsAllowed();
        String path = env.endpointPath("admissionStatus").replace("{admissionId}", String.valueOf(admissionId));
        Map<String, Object> body = new HashMap<>();
        body.put("admissionStatusCode", finalAdmit ? "ADMIT" : "ARR-PEND");
        body.put("journeyStatusCode", finalAdmit ? "IP-J-ST-ADM" : "IP-J-ARR-PEND");
        body.put("bedCode", finalAdmit ? bed.getBedCode() : null);
        body.put("wardCode", null);
        body.put("identifierCode", "OCC");
        body.put("remark", "");
        body.put("reasonId", 0);
        body.put("bed", finalAdmit ? bed.getBedName() : null);
        body.put("ward", bed.getWardName());
        body.put("admissionStatus", finalAdmit ? "Admitted" : "Arrival Pending");
        body.put("journeyStatus", finalAdmit ? "Admitted" : "Arrival Pending");
        body.put("reasonCode", "");
        body.put("username", username);
        body.put("bedId", 0);
        body.put("isSwap", false);
        body.put("createdByid", userId);
        body.put("siteId", env.getSiteId());
        body.put("roomId", bed.getRoomId() != null ? bed.getRoomId() : 0L);
        body.put("roomName", bed.getRoomName());
        if (finalAdmit) {
            body.put("arrivalTime", Instant.now().toString());
        }
        return client.putJson(path, body);
    }

    public JsonNode submitAdmitNursingAssessment(long admissionId, String encounterId, long patientId,
                                                 long userId, String wardName) {
        requireMutationsAllowed();
        Map<String, Object> details = new HashMap<>();
        details.put("canCommunicate", true);
        details.put("canCommunicateClearly", true);
        details.put("typeOfAdmissionToWard", com.medvista.qa.config.IpFlowConfig.load().getAdmissionWardType());
        details.put("wardName", wardName);
        details.put("admitNursingAssessmentStatus", "Pending");

        Map<String, Object> body = new HashMap<>();
        body.put("eventIdentifier", "ADMIT_NURSING_ASSESSMENT");
        body.put("patientId", patientId);
        body.put("encounterId", encounterId);
        body.put("active", true);
        body.put("customerBusinessId", env.getCustomerBusinessId());
        body.put("customerId", env.getCustomerId());
        body.put("siteId", env.getSiteId());
        body.put("createdById", userId);
        body.put("userId", userId);
        body.put("admitType", "");
        body.put("admissionId", String.valueOf(admissionId));
        body.put("admitNursingAssessmentStatus", "Pending");
        body.put("newAdmitNursingAssessment", details);
        return client.postJson(env.endpointPath("admitNursingAssessment"), body);
    }

    public JsonNode initiateDischarge(long admissionId, String encounterId, PatientRecord patient,
                                      long doctorUserId, String doctorFullName) {
        requireMutationsAllowed();
        Map<String, Object> patientDetails = new HashMap<>();
        patientDetails.put("patientName", patient.getFullName());
        patientDetails.put("gender", "M".equalsIgnoreCase(patient.getGender()) ? "Male" : "Female");
        patientDetails.put("age", patient.getAge() + " Yr");
        patientDetails.put("docName", doctorFullName);
        patientDetails.put("physicianId", doctorUserId);

        MasterDataResolver.DischargeTypeRef discType = resolveDischargeType();
        Map<String, Object> dischargeType = new HashMap<>();
        dischargeType.put("id", discType.getId());
        dischargeType.put("name", discType.getName());
        dischargeType.put("identifierCode", discType.getIdentifierCode());
        dischargeType.put("typeIdentifier", "DIS-TYP");

        Map<String, Object> initObj = new HashMap<>();
        initObj.put("dischargeType", dischargeType);
        initObj.put("dischargeStatus", "DISCHARGE_INITIATED");
        initObj.put("initiatedBy", doctorFullName);
        initObj.put("dischargeCarePlanCompleted", true);
        initObj.put("dischargeCarePlanDiscussed", true);
        initObj.put("dischargeCarePlanConcernedAddress", true);
        initObj.put("isReverted", false);

        Map<String, Object> payload = new HashMap<>();
        payload.put("active", true);
        payload.put("eventAction", "ADD");
        payload.put("eventIdentifier", "DISC_IN");
        payload.put("customerId", env.getCustomerId());
        payload.put("customerBusinessId", env.getCustomerBusinessId());
        payload.put("patientId", patient.getCorePatientId());
        payload.put("patientDetails", patientDetails);
        payload.put("encounterId", encounterId);
        payload.put("admissionId", String.valueOf(admissionId));
        payload.put("siteId", env.getSiteId());
        payload.put("userId", doctorUserId);
        payload.put("createdById", doctorUserId);
        payload.put("admitType", "IP");
        payload.put("assessmentType", "IP-DISCHARGE");
        payload.put("source", "IP-DISCHARGE");
        payload.put("initiateDischarge", initObj);
        return client.postJson(env.endpointPath("initiateDischarge"), payload);
    }

    public JsonNode markOrderReconciliation(long admissionId) {
        requireMutationsAllowed();
        String path = env.endpointPath("orderReconciliation") + "?admissionId=" + admissionId;
        return client.postJson(path, Map.of());
    }

    /**
     * Authors the IP Discharge Summary, marks Summary Completion Status = Completed,
     * and completes Admitting Doctor Sign-Off so Completion Status and Sign OFF Status
     * both transition from Pending to Completed.
     */
    public JsonNode completeDischargeSummaryAndSignOff(long admissionId, String encounterId, long patientId,
                                                       long doctorUserId, String doctorFullName, BedInfo bed) {
        requireMutationsAllowed();
        String wardName = (bed != null && bed.getWardName() != null) ? bed.getWardName() : "";
        String bedName = (bed != null && bed.getBedName() != null) ? bed.getBedName() : "";

        Map<String, Object> summaryContent = new HashMap<>();
        summaryContent.put("value", "<p>Course in Hospital: Patient responded well to treatment and is stable for discharge.</p>");

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventAction", "ADD");
        payload.put("eventIdentifier", "DISCHARGE_SUMMARY");
        payload.put("dischargeSummary", summaryContent);
        payload.put("patientId", patientId);
        payload.put("encounterId", encounterId);
        payload.put("admissionId", String.valueOf(admissionId));
        payload.put("admitType", "IP");
        payload.put("assessmentType", "IP-DISCHARGE");
        payload.put("active", true);
        payload.put("customerBusinessId", env.getCustomerBusinessId());
        payload.put("customerId", env.getCustomerId());
        payload.put("siteId", env.getSiteId());
        payload.put("createdById", doctorUserId);
        payload.put("userId", doctorUserId);
        payload.put("wardName", wardName);
        payload.put("bedName", bedName);

        JsonNode created = client.postJson(env.endpointPath("dischargeSummary"), payload);
        Map<String, Object> summaryMap = toMutableMap(created);
        Object summaryIdObj = summaryMap.get("id");
        String summaryId = summaryIdObj != null ? String.valueOf(summaryIdObj) : "";
        if (!summaryId.isEmpty() && !"null".equals(summaryId)) {
            summaryMap.put("eventAction", "UPDATE");
            summaryMap.put("eventReferenceId", summaryId);
        }
        summaryMap.put("dischargeSummaryStatus", "Completed");
        summaryMap.put("wardName", wardName);
        summaryMap.put("bedName", bedName);

        @SuppressWarnings("unchecked")
        Map<String, Object> innerSummary = summaryMap.get("dischargeSummary") instanceof Map
                ? new HashMap<>((Map<String, Object>) summaryMap.get("dischargeSummary"))
                : new HashMap<>(summaryContent);
        innerSummary.put("summaryCompletionTiming",
                Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS).toString());
        innerSummary.put("summaryCompletedBy", doctorFullName);
        summaryMap.put("dischargeSummary", innerSummary);

        JsonNode completed = client.postJson(env.endpointPath("dischargeSummaryComplete"), summaryMap);
        Map<String, Object> signOffMap = (completed != null && completed.isObject())
                ? toMutableMap(completed)
                : new HashMap<>(summaryMap);
        signOffMap.put("signOffStatus", "Completed");
        return client.postJson(env.endpointPath("dischargeSummarySignOff"), signOffMap);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMutableMap(JsonNode node) {
        return ApiClient.JSON.convertValue(node, HashMap.class);
    }

    public JsonNode completeClinicalDischarge(long admissionId, String encounterId, long patientId, long userId) {
        requireMutationsAllowed();
        MasterDataResolver.DischargeTypeRef discType = resolveDischargeType();
        Map<String, Object> clinicalDischarge = Map.of(
                "typeOfDischarge", discType.getName(),
                "dischargeTypeIdentifier", discType.getIdentifierCode(),
                "clinicalDischargeStatus", "Completed"
        );
        Map<String, Object> payload = new HashMap<>();
        payload.put("eventIdentifier", "CLINICAL_DISCHARGE");
        payload.put("patientId", patientId);
        payload.put("encounterId", encounterId);
        payload.put("active", true);
        payload.put("customerBusinessId", env.getCustomerBusinessId());
        payload.put("customerId", env.getCustomerId());
        payload.put("siteId", env.getSiteId());
        payload.put("createdById", userId);
        payload.put("userId", userId);
        payload.put("admitType", "IP");
        payload.put("admissionId", String.valueOf(admissionId));
        payload.put("clinicalDischarge", clinicalDischarge);
        return client.postJson(env.endpointPath("clinicalDischarge"), payload);
    }

    public JsonNode getPharmacyCounters(long userId) {
        String path = env.endpointPath("pharmacyCounters")
                + "?siteId=" + env.getSiteId()
                + "&billingSource=PHARMACY"
                + "&coreUserId=" + userId;
        return client.getJson(path);
    }

    public JsonNode getActiveShift(String username, String shiftSource) {
        String encodedUser = java.net.URLEncoder.encode(username, java.nio.charset.StandardCharsets.UTF_8)
                .replace("+", "%20");
        String path = env.endpointPath("activeShift")
                + "?userName=" + encodedUser
                + "&shiftSource=" + shiftSource;
        return client.getJson(path);
    }

    public JsonNode ensureActivePharmacyShift(long userId, String username, String storeName) {
        JsonNode activeRoot = getActiveShift(username, "PHARMACY");
        JsonNode activeData = activeRoot.path("data");
        if (activeData.isObject() && activeData.path("id").asLong(0L) > 0L
                && activeData.path("shiftEnd").isNull()) {
            return activeData;
        }

        requireMutationsAllowed();
        JsonNode countersRoot = getPharmacyCounters(userId);
        JsonNode counters = countersRoot.has("data") ? countersRoot.get("data") : countersRoot;
        JsonNode matchedCounter = null;
        if (counters.isArray()) {
            for (JsonNode c : counters) {
                if (c.path("name").asText("").trim().equalsIgnoreCase(storeName.trim())) {
                    matchedCounter = c;
                    break;
                }
            }
            if (matchedCounter == null && !counters.isEmpty()) {
                matchedCounter = counters.get(0);
            }
        }
        if (matchedCounter == null) {
            throw new IllegalStateException("No Pharmacy counter mapped for user '" + username
                    + "' (store='" + storeName + "') to start shift.");
        }

        Map<String, Object> userObj = new HashMap<>();
        userObj.put("id", userId);
        userObj.put("username", username);

        Map<String, Object> body = new HashMap<>();
        body.put("siteId", env.getSiteId());
        body.put("customerBusinessId", env.getCustomerBusinessId());
        body.put("shiftSource", "PHARMACY");
        body.put("counterId", matchedCounter.path("id").asLong());
        body.put("counterName", matchedCounter.path("name").asText(storeName));
        body.put("counterIdentifierCode", matchedCounter.path("identifierCode").asText(""));
        body.put("mdmHisLocationId", matchedCounter.path("mdmHisLocationId").asLong(matchedCounter.path("id").asLong()));
        body.put("openingBalance", 0);
        body.put("user", userObj);
        return client.postJson(env.endpointPath("startShift"), body);
    }

    public JsonNode getPharmacyPendingItems(String encounterId, long storeMdmId) {
        String path = env.endpointPath("pharmacyPendingItems")
                .replace("{encounterId}", encounterId)
                + "?siteId=" + env.getSiteId()
                + "&storeMdmId=" + storeMdmId;
        return client.getJson(path);
    }

    public JsonNode completePharmacyStoreClearance(long admissionId, String encounterId, long patientId,
                                                   long wardId, long userId, String fullName, String storeName) {
        requireMutationsAllowed();
        JsonNode countersRoot = getPharmacyCounters(userId);
        JsonNode counters = countersRoot.has("data") ? countersRoot.get("data") : countersRoot;
        long storeMdmId = 0L;
        String matchedStoreName = storeName;
        if (counters.isArray()) {
            for (JsonNode c : counters) {
                String name = c.path("name").asText("").trim();
                if (name.equalsIgnoreCase(storeName.trim())) {
                    storeMdmId = c.path("mdmHisLocationId").asLong(0L);
                    matchedStoreName = name;
                    break;
                }
            }
            if (storeMdmId <= 0L) {
                for (JsonNode c : counters) {
                    String name = c.path("name").asText("").trim();
                    if (name.toLowerCase().contains(storeName.trim().toLowerCase())
                            || storeName.trim().toLowerCase().contains(name.toLowerCase())) {
                        storeMdmId = c.path("mdmHisLocationId").asLong(0L);
                        matchedStoreName = name;
                        break;
                    }
                }
            }
            if (storeMdmId <= 0L && !counters.isEmpty()) {
                JsonNode first = counters.get(0);
                storeMdmId = first.path("mdmHisLocationId").asLong(first.path("id").asLong(0L));
                matchedStoreName = first.path("name").asText(storeName);
            }
        }
        if (storeMdmId <= 0L) {
            throw new IllegalStateException("Unable to resolve Pharmacy counter mdmHisLocationId for store: " + storeName);
        }

        JsonNode pendingRoot = getPharmacyPendingItems(encounterId, storeMdmId);
        JsonNode pendingData = pendingRoot.has("data") ? pendingRoot.get("data") : pendingRoot;
        String snapshotHash = pendingData.path("snapshotHash").asText("");
        JsonNode totalsNode = pendingData.path("totals");
        long storeId = pendingData.path("store").path("storeId").asLong(storeMdmId);
        String resolvedStore = pendingData.path("store").path("storeName").asText(matchedStoreName);

        Map<String, Object> pendingSnapshot = new HashMap<>();
        pendingSnapshot.put("pendingDispense", totalsNode.path("pendingDispense").asInt(0));
        pendingSnapshot.put("partiallyDispensed", totalsNode.path("partiallyDispensed").asInt(0));
        pendingSnapshot.put("outOfStockOrScreening", totalsNode.path("outOfStockOrScreening").asInt(0));
        pendingSnapshot.put("returnPending", totalsNode.path("returnPending").asInt(0));

        Map<String, Object> clearance = new HashMap<>();
        clearance.put("departmentName", "Pharmacy");
        clearance.put("departmentClearanceEnumStatus", "Completed");
        clearance.put("wardStatus", "Completed");
        clearance.put("capturedBy", fullName);
        clearance.put("dateTime", Instant.now().toString());
        clearance.put("encounterType", "IP");
        clearance.put("decision", "NONE_PENDING");
        clearance.put("snapshotHash", snapshotHash);
        clearance.put("pendingSnapshot", pendingSnapshot);
        clearance.put("storeId", storeId);
        clearance.put("storeMdmId", storeMdmId);
        clearance.put("storeName", resolvedStore);
        if (wardId > 0L) {
            clearance.put("wardId", wardId);
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventIdentifier", "PHARMA_DEPARTMENT_CLEARANCE");
        payload.put("patientId", patientId);
        payload.put("encounterId", encounterId);
        payload.put("admissionId", admissionId);
        payload.put("admitType", "IP");
        payload.put("active", true);
        payload.put("customerBusinessId", env.getCustomerBusinessId());
        payload.put("customerId", env.getCustomerId());
        payload.put("siteId", env.getSiteId());
        payload.put("createdById", userId);
        payload.put("userId", userId);
        payload.put("departmentClearance", clearance);
        return client.postJson(env.endpointPath("departmentClearance"), payload);
    }

    public JsonNode completeDepartmentClearance(long admissionId, String encounterId, long patientId,
                                                long userId, String username) {
        return completeDepartmentClearance(admissionId, encounterId, patientId, userId, username, "Clinical");
    }

    public JsonNode completeDepartmentClearance(long admissionId, String encounterId, long patientId,
                                                long userId, String username, String departmentName) {
        requireMutationsAllowed();
        Map<String, Object> clearance = new HashMap<>();
        clearance.put("capturedBy", username);
        clearance.put("noOrdersCompleted", true);
        clearance.put("pharmacyReturnsCompleted", true);
        clearance.put("chargeableItemsIncluded", true);
        clearance.put("finalDischargeApproved", true);
        clearance.put("departmentName", departmentName);
        clearance.put("wardStatus", "Completed");
        clearance.put("dateTime", Instant.now().toString());
        clearance.put("dischargeMedicationPlaced", true);
        clearance.put("dischargeSummaryCompleted", true);
        clearance.put("noNursingActivityPending", true);
        clearance.put("allDischargeActionsCompleted", true);
        clearance.put("isDepartmentCompleted", true);
        clearance.put("departmentClearanceEnumStatus", "Completed");

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventIdentifier", "DEPARTMENT_CLEARANCE");
        payload.put("patientId", patientId);
        payload.put("encounterId", encounterId);
        payload.put("admissionId", String.valueOf(admissionId));
        payload.put("active", true);
        payload.put("customerBusinessId", env.getCustomerBusinessId());
        payload.put("customerId", env.getCustomerId());
        payload.put("siteId", env.getSiteId());
        payload.put("createdById", userId);
        payload.put("userId", userId);
        payload.put("admitType", "IP");
        payload.put("eventReferenceId", null);
        payload.put("departmentClearance", clearance);
        return client.postJson(env.endpointPath("departmentClearance"), payload);
    }

    public void completeAllRequiredDepartmentClearances(long admissionId, String encounterId, long patientId,
                                                        long userId, String username) {
        completeAllRequiredDepartmentClearances(admissionId, encounterId, patientId, userId, username,
                com.medvista.qa.config.IpFlowConfig.load().getRequiredClearanceDepartments());
    }

    public void completeAllRequiredDepartmentClearances(long admissionId, String encounterId, long patientId,
                                                        long userId, String username,
                                                        java.util.List<String> departments) {
        int succeeded = 0;
        for (String dept : departments) {
            try {
                completeDepartmentClearance(admissionId, encounterId, patientId, userId, username, dept);
                succeeded++;
            } catch (ApiException ex) {
                org.apache.logging.log4j.LogManager.getLogger(IpClinicalApiClient.class)
                        .warn("Skipping department clearance '{}' due to HTTP {}: {}",
                                dept, ex.getStatus(), ex.getMessage());
            }
        }
        if (succeeded == 0 && !departments.isEmpty()) {
            throw new IllegalStateException("All department clearance calls failed for admission " + admissionId);
        }
    }

    public JsonNode markDischargeBedReady(long admissionId, String encounterId, long patientId, long userId) {
        requireMutationsAllowed();
        Map<String, Object> bedStatus = new HashMap<>();
        bedStatus.put("assignedTo", null);
        bedStatus.put("bedStatus", "BedReady");
        bedStatus.put("capturedOn", null);
        bedStatus.put("completedOn", null);

        Map<String, Object> payload = new HashMap<>();
        payload.put("eventIdentifier", "BED_STATUS_UPDATE");
        payload.put("patientId", patientId);
        payload.put("encounterId", encounterId);
        payload.put("active", true);
        payload.put("customerBusinessId", env.getCustomerBusinessId());
        payload.put("customerId", env.getCustomerId());
        payload.put("siteId", env.getSiteId());
        payload.put("createdById", userId);
        payload.put("eventReferenceId", null);
        payload.put("userId", userId);
        payload.put("admitType", "IP");
        payload.put("admissionId", String.valueOf(admissionId));
        payload.put("bedStatus", bedStatus);
        return client.postJson(env.endpointPath("dischargeBedStatus"), payload);
    }

    public JsonNode completeFinalDischarge(long admissionId, String encounterId, long patientId, long userId) {
        requireMutationsAllowed();
        Map<String, Object> dischargeComplete = new HashMap<>();
        dischargeComplete.put("medicalCertificate", true);
        dischargeComplete.put("patientValuables", true);
        dischargeComplete.put("followUpAppointment", true);
        dischargeComplete.put("dischargeSummary", true);
        dischargeComplete.put("visitorPass", true);
        dischargeComplete.put("clinicalDischargeCompleted", true);
        dischargeComplete.put("finalDischargeCompleted", true);
        dischargeComplete.put("ispatientVacatedBed", true);
        dischargeComplete.put("vacatedRemark", "");
        dischargeComplete.put("sendMaintenanceRequest", false);
        dischargeComplete.put("sendHouseKeepingRequest", false);

        Map<String, Object> payload = new HashMap<>();
        payload.put("active", true);
        payload.put("eventAction", "ADD");
        payload.put("eventIdentifier", "DISC_CMPT");
        payload.put("customerId", env.getCustomerId());
        payload.put("customerBusinessId", env.getCustomerBusinessId());
        payload.put("patientId", patientId);
        payload.put("encounterId", encounterId);
        payload.put("admissionId", String.valueOf(admissionId));
        payload.put("siteId", env.getSiteId());
        payload.put("userId", userId);
        payload.put("createdById", userId);
        payload.put("admitType", "IP");
        payload.put("assessmentType", "IP-DISCHARGE");
        payload.put("dischargeComplete", dischargeComplete);
        return client.postJson(env.endpointPath("dischargeComplete"), payload);
    }

    private void requireMutationsAllowed() {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new IllegalStateException("Refusing mutating clinical API call because allowMutations=false.");
        }
    }
}
