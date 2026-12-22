package com.medvista.qa.flows;

import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.models.UserProfile;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.core.RoleSessionManager;
import com.medvista.qa.security.CredentialProvider;
import com.medvista.qa.ui.pages.auth.LoginPage;
import com.medvista.qa.ui.pages.home.HomeLauncherPage;
import com.microsoft.playwright.Page;
import io.qameta.allure.Allure;

/**
 * Reusable authentication and role-switching business actions across UI and API.
 */
public class AuthFlow {

    public HomeLauncherPage loginFreshViaUi(UserRole role) {
        return Allure.step("Authenticate via UI as " + role.getDisplayName(), () -> {
            Page page = PlaywrightManager.initSession();
            return new LoginPage(page).open().loginAs(role);
        });
    }

    public HomeLauncherPage switchToRole(UserRole role) {
        return Allure.step("Switch active browser session to role: " + role.getDisplayName(), () -> {
            Page page = RoleSessionManager.switchToRole(role, p -> new LoginPage(p).open().loginAs(role));
            return new HomeLauncherPage(page).waitUntilLoaded();
        });
    }

    public UserProfile fetchAuthenticatedProfile(UserRole role) {
        CredentialProvider.Credentials creds = CredentialProvider.getRequired(role);
        try (ApiClient api = new ApiClient()) {
            AuthApiClient authApi = new AuthApiClient(api);
            authApi.login(role);
            return authApi.getUserProfile(creds.getUsername());
        }
    }
}
