package com.medvista.qa.tests.smoke;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.extensions.BaseTest;
import com.medvista.qa.extensions.RequiresRoles;
import com.medvista.qa.ui.pages.auth.LoginPage;
import com.medvista.qa.ui.pages.home.HomeLauncherPage;
import com.microsoft.playwright.Page;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("Authentication & Navigation Shell")
@Tag("smoke")
@Tag("readonly")
class AuthAndNavigationSmokeTest extends BaseTest {

    @Test
    @Story("Login Screen Controls & Validation")
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("Login page renders VistaMax branding, reactive controls, and rejects invalid credentials")
    @Description("Verifies #/auth/login DOM controls, password visibility toggle, and Invalid user credentials error.")
    void shouldRenderLoginControlsAndRejectInvalidCredentials() {
        Page page = newBrowserPage();
        LoginPage loginPage = new LoginPage(page).open();

        assertThat(loginPage.isLoaded()).isTrue();
        assertThat(loginPage.brandHeading()).containsIgnoringCase("VistaMax");
        assertThat(loginPage.isForgotPasswordVisible()).isTrue();
        assertThat(loginPage.isRememberMeVisible()).isTrue();
        assertThat(loginPage.passwordInputType()).isEqualTo("password");

        loginPage.togglePasswordVisibility();
        assertThat(loginPage.passwordInputType()).isEqualTo("text");

        loginPage.loginExpectingFailure("invalid.qa.user", "WrongPassword123!");
        assertThat(loginPage.getErrorMessage()).containsIgnoringCase("Invalid user credentials");
    }

    @Test
    @Story("Admin Authentication & App Launcher")
    @Severity(SeverityLevel.BLOCKER)
    @RequiresRoles({UserRole.ADMIN})
    @DisplayName("Valid Admin user signs in to Home Launcher and sees IP ADT & Clinical modules, then logs out")
    void shouldSignInAsAdminNavigateHomeAndLogout() {
        HomeLauncherPage home = authFlow.loginFreshViaUi(UserRole.ADMIN);

        assertThat(home.currentUrl()).contains("/#/home");
        assertThat(home.isModuleTileVisible("Admission, Discharge & Transfer (ADT)")).isTrue();
        assertThat(home.isModuleTileVisible("Front Desk Management")).isTrue();
        assertThat(home.isModuleTileVisible("In Patient")).isTrue();
        assertThat(home.isModuleTileVisible("Clinical-station")).isTrue();

        home.topBar().logoutViaProfileModal();
        assertThat(home.currentUrl()).contains("/#/auth/login");
    }
}
