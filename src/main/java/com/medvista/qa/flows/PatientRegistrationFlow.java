package com.medvista.qa.flows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.PatientApiClient;
import com.medvista.qa.api.models.PatientRecord;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.core.ScenarioContext;
import com.medvista.qa.data.TestDataFactory;
import com.medvista.qa.ui.pages.fdm.ExpressRegistrationPage;
import com.microsoft.playwright.Response;
import io.qameta.allure.Allure;

/**
 * Patient registration flows supporting both full UI registration and fast API seeding.
 */
public class PatientRegistrationFlow {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public PatientRecord registerPatientViaUi() {
        requireMutationsAllowed();
        return Allure.step("Register new synthetic patient via FDM Express Registration UI", () -> {
            PatientRecord patient = TestDataFactory.newSyntheticIpPatient();
            ExpressRegistrationPage page = new ExpressRegistrationPage(PlaywrightManager.getPage()).open();
            Response res = page.registerQuickPatient(patient);
            if (!res.ok() && res.status() == 400 && res.text().contains("addedPerson")) {
                // Retry once on transient utkal-dev backend NPE ("addedPerson is null")
                patient = TestDataFactory.newSyntheticIpPatient();
                page = new ExpressRegistrationPage(PlaywrightManager.getPage()).open();
                res = page.registerQuickPatient(patient);
            }
            if (!res.ok()) {
                throw new IllegalStateException("UI Patient Registration failed with HTTP " + res.status() + ": " + res.text());
            }
            JsonNode root = MAPPER.readTree(res.text());
            JsonNode data = root.has("data") ? root.get("data") : root;
            if (data.hasNonNull("id")) {
                patient.setCorePatientId(data.get("id").asLong());
            }
            if (data.hasNonNull("mpi")) {
                patient.setMpi(data.get("mpi").asText());
            }
            ScenarioContext.journey().setPatient(patient);
            return patient;
        });
    }

    public PatientRecord seedPatientViaApi(UserRole role) {
        requireMutationsAllowed();
        PatientRecord patient = TestDataFactory.newSyntheticIpPatient();
        return Allure.step("Seed synthetic patient via Core Patient API", () -> {
            try (ApiClient api = new ApiClient()) {
                new AuthApiClient(api).login(role);
                PatientApiClient patientApi = new PatientApiClient(api);
                patientApi.checkDuplicateMatch(patient);
                PatientRecord created = patientApi.quickRegisterPatient(patient);
                ScenarioContext.journey().setPatient(created);
                return created;
            }
        });
    }

    private static void requireMutationsAllowed() {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new IllegalStateException("Refusing patient creation because allowMutations=false.");
        }
    }
}
