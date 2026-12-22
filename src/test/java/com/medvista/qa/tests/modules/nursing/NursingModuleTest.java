package com.medvista.qa.tests.modules.nursing;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.medvista.qa.ui.pages.clinical.AdmitNursingAssessmentPage;
import com.medvista.qa.ui.pages.clinical.NursingDashboardPage;
import com.medvista.qa.ui.pages.clinical.PendingAcknowledgementPage;
import com.microsoft.playwright.Page;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("Nursing")
public class NursingModuleTest extends TestNgBaseTest {

    @Test(groups = {"regression", "nursing", "readonly"},
            description = "Verify Nursing Dashboard, Pending Acknowledgement & Admit Nursing Assessment UI screens")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldLoadNursingLifecycleScreens() {
        requireRoles(UserRole.ADMIN);
        Page page = authFlow.switchToRole(UserRole.ADMIN).page();
        assertThat(new NursingDashboardPage(page).open().isLoaded()).isTrue();
        assertThat(new PendingAcknowledgementPage(page).open().isLoaded()).isTrue();
        assertThat(new AdmitNursingAssessmentPage(page).open().isLoaded()).isTrue();
    }
}
