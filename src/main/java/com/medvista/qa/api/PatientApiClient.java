package com.medvista.qa.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.medvista.qa.api.models.PatientRecord;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;

import java.util.HashMap;
import java.util.Map;

/**
 * Core patient registration &amp; search microservice client (/core/patient/*).
 */
public class PatientApiClient {

    private final ApiClient client;
    private final EnvironmentConfig env;

    public PatientApiClient(ApiClient client) {
        this.client = client;
        this.env = ConfigManager.getInstance().environment();
    }

    public JsonNode checkDuplicateMatch(PatientRecord patient) {
        Map<String, Object> body = new HashMap<>();
        body.put("firstname", patient.getFirstName());
        body.put("lastname", patient.getLastName());
        body.put("gender", patient.getGender());
        body.put("mobile", patient.getMobile());
        body.put("dob", patient.getDobEpochMs());
        return client.postJson(env.endpointPath("quickMatch"), body);
    }

    public PatientRecord quickRegisterPatient(PatientRecord patient) {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new IllegalStateException("Refusing API patient registration because allowMutations=false.");
        }

        Map<String, Object> nameMap = new HashMap<>();
        nameMap.put("firstname", patient.getFirstName());
        nameMap.put("middlename", patient.getMiddleName());
        nameMap.put("lastname", patient.getLastName());

        Map<String, Object> telecomMap = new HashMap<>();
        telecomMap.put("countryCode", env.getDefaultCountryCode());
        telecomMap.put("number", patient.getMobile());
        telecomMap.put("telecomTypeIdentifier", "Mobile");

        Map<String, Object> addressMap = new HashMap<>();
        addressMap.put("nationality", "IND");
        addressMap.put("nationalityName", patient.getNationality());

        Map<String, Object> customerBase = new HashMap<>();
        customerBase.put("customerId", env.getCustomerId());
        customerBase.put("customerBusinessId", env.getCustomerBusinessId());
        customerBase.put("siteId", env.getSiteId());

        Map<String, Object> payload = new HashMap<>();
        payload.put("name", nameMap);
        payload.put("salutaionIdentifierCode", patient.getSalutation());
        payload.put("age", patient.getAge());
        payload.put("dob", patient.getDobEpochMs());
        payload.put("estimatedAge", true);
        payload.put("genderIdentifier", patient.getGender());
        payload.put("telecom", telecomMap);
        payload.put("primaryAddress", addressMap);
        payload.put("customerTransactionBase", customerBase);
        payload.put("source", "FDM");

        JsonNode res = client.postJson(env.endpointPath("quickRegister"), payload);
        JsonNode data = res.has("data") ? res.get("data") : res;
        if (data.hasNonNull("id")) {
            patient.setCorePatientId(data.get("id").asLong());
        }
        if (data.hasNonNull("mpi")) {
            patient.setMpi(data.get("mpi").asText());
        }
        if (data.hasNonNull("patientName")) {
            patient.setFullName(data.get("patientName").asText());
        }
        return patient;
    }

    public JsonNode searchPatients(String query) {
        String path = env.endpointPath("patientList")
                .replace("{customerId}", String.valueOf(env.getCustomerId()))
                + "?pageSize=15&pageNo=0&search=" + query;
        return client.getJson(path);
    }
}
