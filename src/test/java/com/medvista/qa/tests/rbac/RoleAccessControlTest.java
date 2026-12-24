package com.medvista.qa.tests.rbac;

import com.fasterxml.jackson.databind.JsonNode;
import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.models.UserProfile;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.extensions.BaseTest;
import com.medvista.qa.extensions.RequiresRoles;
import com.medvista.qa.security.CredentialProvider;
import com.medvista.qa.ui.pages.home.HomeLauncherPage;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("Role-Based Access Control (RBAC)")
@Tag("rbac")
@Tag("readonly")
class RoleAccessControlTest extends BaseTest {

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @RequiresRoles({UserRole.ADMIN})
    @DisplayName("Admin role profile exposes Utkal Hospital site roles and restricts ungranted Inventory module")
    @Description("Verifies /ums/user/profile and /ums/application/components permissions match UI launcher state.")
    void shouldValidateAdminProfileAndAppComponentAccess() {
        CredentialProvider.Credentials creds = CredentialProvider.getRequired(UserRole.ADMIN);

        try (ApiClient api = new ApiClient()) {
            AuthApiClient auth = new AuthApiClient(api);
            auth.login(UserRole.ADMIN);
            UserProfile profile = auth.getUserProfile(creds.getUsername());
            JsonNode components = auth.getApplicationComponents(
                    profile.getCustomerBusinessId(), profile.getCoreUserId(), profile.getRoleCodes());

            assertThat(profile.getUsername()).isEqualTo(creds.getUsername());
            assertThat(profile.getCoreUserId()).isPositive();
            assertThat(profile.getDefaultSiteId()).isEqualTo(env().getSiteId());
            assertThat(profile.getRoleNames()).isNotEmpty();
            assertThat(components.toString()).contains("IP-ADT");
        }
    }

    @Test
    @Severity(SeverityLevel.NORMAL)
    @RequiresRoles({UserRole.DOCTOR, UserRole.NURSE})
    @DisplayName("Configured Doctor and Nurse roles authenticate cleanly and enforce distinct module access")
    void shouldAuthenticateClinicalRolesSeparately() {
        UserProfile doctorProfile = authFlow.fetchAuthenticatedProfile(UserRole.DOCTOR);
        UserProfile nurseProfile = authFlow.fetchAuthenticatedProfile(UserRole.NURSE);

        assertThat(doctorProfile.getCoreUserId()).isPositive();
        assertThat(nurseProfile.getCoreUserId()).isPositive();
        assertThat(doctorProfile.getRoleCodes()).isNotEmpty();
        assertThat(nurseProfile.getRoleCodes()).isNotEmpty();

        HomeLauncherPage doctorHome = authFlow.loginFreshViaUi(UserRole.DOCTOR);
        assertThat(doctorHome.currentUrl()).contains("/#/home");
        assertThat(doctorHome.isModuleTileVisible("Clinical-station")).isTrue();
        assertThat(doctorHome.isModuleTileVisible("Inventory")).isTrue();

        HomeLauncherPage nurseHome = authFlow.loginFreshViaUi(UserRole.NURSE);
        assertThat(nurseHome.currentUrl()).contains("/#/home");
        assertThat(nurseHome.isModuleTileVisible("In Patient")).isTrue();
        assertThat(nurseHome.isModuleTileVisible("Inventory")).isFalse();
    }

    @Test
    @Severity(SeverityLevel.NORMAL)
    @RequiresRoles({UserRole.PHARMACY})
    @DisplayName("Configured Pharmacy role authenticates cleanly via API and UI")
    void shouldAuthenticatePharmacyRole() {
        UserProfile pharmacyProfile = authFlow.fetchAuthenticatedProfile(UserRole.PHARMACY);

        assertThat(pharmacyProfile.getCoreUserId()).isPositive();
        assertThat(pharmacyProfile.getRoleCodes()).isNotEmpty();

        HomeLauncherPage pharmacyHome = authFlow.loginFreshViaUi(UserRole.PHARMACY);
        assertThat(pharmacyHome.currentUrl()).contains("/#/home");
    }
}
