package com.medvista.qa.tests.modules.opd;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.medvista.qa.ui.pages.home.HomeLauncherPage;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("OPD & Front Desk")
public class OpdModuleTest extends TestNgBaseTest {

    @Test(groups = {"smoke", "regression", "opd", "readonly"},
            description = "Verify Front Desk & OPD launcher tiles render for Admin role")
    @Severity(SeverityLevel.NORMAL)
    public void shouldVerifyOpdAndFrontDeskLauncherAccess() {
        requireRoles(UserRole.ADMIN);
        HomeLauncherPage home = authFlow.loginFreshViaUi(UserRole.ADMIN);
        assertThat(home.currentUrl()).contains("/#/home");
        assertThat(home.isModuleTileVisible("Front Desk Management")).isTrue();
    }
}
