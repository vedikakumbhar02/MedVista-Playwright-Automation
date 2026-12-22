package com.medvista.qa.tests.modules.registration;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.medvista.qa.ui.pages.auth.LoginPage;
import com.medvista.qa.ui.pages.fdm.ExpressRegistrationPage;
import com.microsoft.playwright.Page;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("Patient Registration")
public class PatientRegistrationModuleTest extends TestNgBaseTest {

    @Test(groups = {"smoke", "regression", "patient-registration", "readonly"},
            description = "Verify Login screen renders VistaMax controls and rejects invalid credentials")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldValidateLoginScreenControls() {
        Page page = newBrowserPage();
        LoginPage loginPage = new LoginPage(page).open();
        assertThat(loginPage.isLoaded()).isTrue();
        assertThat(loginPage.brandHeading()).containsIgnoringCase("VistaMax");
        loginPage.loginExpectingFailure("invalid.qa.user", "WrongPassword123!");
        assertThat(loginPage.getErrorMessage()).containsIgnoringCase("Invalid user credentials");
    }

    @Test(groups = {"smoke", "regression", "patient-registration", "readonly"},
            description = "Verify Express Patient Registration screen loads cleanly for Admin")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldLoadExpressRegistrationScreen() {
        requireRoles(UserRole.ADMIN);
        Page page = authFlow.switchToRole(UserRole.ADMIN).page();
        ExpressRegistrationPage regPage = new ExpressRegistrationPage(page).open();
        assertThat(regPage.isLoaded()).isTrue();
    }
}
