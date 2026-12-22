package com.medvista.qa.tests.modules.clinical;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.medvista.qa.ui.pages.clinical.DischargeOrderPage;
import com.medvista.qa.ui.pages.clinical.DischargeSignOffPage;
import com.medvista.qa.ui.pages.home.HomeLauncherPage;
import com.microsoft.playwright.Page;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("Clinical Station")
public class ClinicalModuleTest extends TestNgBaseTest {

    @Test(groups = {"regression", "clinical", "readonly"},
            description = "Verify Doctor role Clinical-station access and Clinical Discharge Order & Sign-Off screens")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldVerifyClinicalStationScreens() {
        requireRoles(UserRole.DOCTOR);
        HomeLauncherPage doctorHome = authFlow.loginFreshViaUi(UserRole.DOCTOR);
        assertThat(doctorHome.isModuleTileVisible("Clinical-station")).isTrue();

        Page page = doctorHome.page();
        assertThat(new DischargeSignOffPage(page).open().isLoaded()).isTrue();
        assertThat(new DischargeOrderPage(page).open().isLoaded()).isTrue();
    }
}
