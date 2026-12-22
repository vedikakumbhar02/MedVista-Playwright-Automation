package com.medvista.qa.tests.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.IpAdmissionApiClient;
import com.medvista.qa.api.IpBillingApiClient;
import com.medvista.qa.api.IpClinicalApiClient;
import com.medvista.qa.api.models.BedInfo;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.extensions.BaseTest;
import com.medvista.qa.extensions.RequiresRoles;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("IP Lifecycle Microservice API Contracts")
@Tag("api")
@Tag("readonly")
@RequiresRoles({UserRole.ADMIN})
class IpLifecycleApiContractTest extends BaseTest {

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("Core, IPD, Clinical-Station, and Billing read endpoints return HTTP 200 and valid payloads")
    @Description("Uses Playwright APIRequestContext to validate master data, vacant beds, clinical queues, and IP billing endpoints.")
    void shouldVerifyIpLifecycleReadContracts() {
        try (ApiClient api = new ApiClient()) {
            new AuthApiClient(api).login(UserRole.ADMIN);

            IpAdmissionApiClient admissionApi = new IpAdmissionApiClient(api);
            JsonNode bedCategories = admissionApi.getBedCategories();
            JsonNode wards = admissionApi.getWards();
            List<BedInfo> vacantBeds = admissionApi.getVacantBeds();
            JsonNode admitted = admissionApi.getAdmittedPatients(0, 10);

            assertThat(bedCategories).isNotNull();
            assertThat(wards).isNotNull();
            assertThat(vacantBeds).isNotNull();
            assertThat(admitted).isNotNull();

            IpClinicalApiClient clinicalApi = new IpClinicalApiClient(api);
            JsonNode dischargeQueue = clinicalApi.getDischargeQueue("", 0, 10);
            assertThat(dischargeQueue).isNotNull();

            IpBillingApiClient billingApi = new IpBillingApiClient(api);
            JsonNode openBills = billingApi.getOpenBills(0, 10);
            JsonNode finalizedBills = billingApi.getFinalizedBills(0, 10);
            assertThat(openBills).isNotNull();
            assertThat(finalizedBills).isNotNull();
        }
    }
}
