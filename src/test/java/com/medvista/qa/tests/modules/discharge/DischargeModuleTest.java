package com.medvista.qa.tests.modules.discharge;

import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.IpClinicalApiClient;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.testng.TestNgBaseTest;
import com.medvista.qa.ui.pages.adt.DischargeRequestPage;
import com.medvista.qa.ui.pages.clinical.DischargeTrackerPage;
import com.medvista.qa.ui.pages.clinical.DischargedPatientPage;
import com.microsoft.playwright.Page;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("IP Discharge")
public class DischargeModuleTest extends TestNgBaseTest {

    @Test(groups = {"smoke", "regression", "discharge", "api", "readonly"},
            description = "Verify Discharge Queue API and Discharge Tracker / Request / Discharged Patients UI screens")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldVerifyDischargeQueueAndLifecycleScreens() {
        requireRoles(UserRole.ADMIN);
        try (ApiClient api = new ApiClient()) {
            new AuthApiClient(api).login(UserRole.ADMIN);
            assertThat(new IpClinicalApiClient(api).getDischargeQueue("", 0, 10)).isNotNull();
        }

        Page page = authFlow.switchToRole(UserRole.ADMIN).page();
        DischargeTrackerPage tracker = new DischargeTrackerPage(page).open();
        assertThat(tracker.isLoaded()).isTrue();
        tracker.openClinicalDischargeTab();
        tracker.openDepartmentClearanceTab();
        tracker.openFinalDischargeTab();

        assertThat(new DischargeRequestPage(page).open().isLoaded()).isTrue();
        assertThat(new DischargedPatientPage(page).openDischargedPatients().table().isVisible()).isTrue();
    }
}
