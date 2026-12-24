package com.medvista.qa.tests.modules.pharmacy;

import com.fasterxml.jackson.databind.JsonNode;
import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.IpClinicalApiClient;
import com.medvista.qa.api.models.UserProfile;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.security.CredentialProvider;
import com.medvista.qa.testng.TestNgBaseTest;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("Pharmacy")
public class PharmacyModuleTest extends TestNgBaseTest {

    @Test(groups = {"regression", "pharmacy", "api", "readonly"},
            description = "Verify IP Pharmacy counters API returns configured hospital pharmacy stores")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldVerifyPharmacyCountersContract() {
        requireRoles(UserRole.ADMIN);
        try (ApiClient api = new ApiClient()) {
            AuthApiClient auth = new AuthApiClient(api);
            auth.login(UserRole.ADMIN);
            String username = CredentialProvider.getRequired(UserRole.ADMIN).getUsername();
            UserProfile profile = auth.getUserProfile(username);
            JsonNode counters = new IpClinicalApiClient(api).getPharmacyCounters(profile.getCoreUserId());
            assertThat(counters).isNotNull();
            JsonNode data = counters.has("data") ? counters.get("data") : counters;
            assertThat(data.isArray()).isTrue();
            assertThat(data.size()).isGreaterThan(0);
        }
    }

    @Test(groups = {"regression", "pharmacy", "rbac", "readonly"},
            description = "Verify Pharmacy role authenticates cleanly and resolves user profile")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldAuthenticatePharmacyRoleProfile() {
        requireRoles(UserRole.PHARMACY);
        UserProfile profile = authFlow.fetchAuthenticatedProfile(UserRole.PHARMACY);
        assertThat(profile.getCoreUserId()).isPositive();
        assertThat(profile.getRoleCodes()).isNotEmpty();
    }
}
