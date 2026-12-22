package com.medvista.qa.tests.modules.admission;

import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.IpAdmissionApiClient;
import com.medvista.qa.api.models.IpJourneyState;
import com.medvista.qa.config.IpFlowConfig;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.flows.DischargeAndBillingFlow;
import com.medvista.qa.flows.IpEndToEndOrchestrator;
import com.medvista.qa.testng.TestNgBaseTest;
import com.medvista.qa.ui.pages.adt.AdtDashboardPage;
import com.medvista.qa.ui.pages.adt.AllAdmissionsPage;
import com.medvista.qa.ui.pages.adt.BedOccupancyPage;
import com.microsoft.playwright.Page;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("IP Admission")
public class IpAdmissionModuleTest extends TestNgBaseTest {

    private final IpEndToEndOrchestrator orchestrator = new IpEndToEndOrchestrator();
    private final DischargeAndBillingFlow cleanupFlow = new DischargeAndBillingFlow();

    @AfterMethod(alwaysRun = true)
    public void cleanupBedIfAllocated() {
        cleanupFlow.releaseAllocatedBedIfNeeded(UserRole.ADMIN);
    }

    @Test(groups = {"smoke", "regression", "admission", "readonly"},
            description = "Verify ADT Dashboard, Bed Occupancy, All Admissions UI & Vacant Beds API")
    @Severity(SeverityLevel.CRITICAL)
    public void shouldVerifyAdmissionScreensAndVacantBedsContract() {
        requireRoles(UserRole.ADMIN);
        try (ApiClient api = new ApiClient()) {
            new AuthApiClient(api).login(UserRole.ADMIN);
            IpAdmissionApiClient admissionApi = new IpAdmissionApiClient(api);
            assertThat(admissionApi.getBedCategories()).isNotNull();
            assertThat(admissionApi.getWards()).isNotNull();
            assertThat(admissionApi.getVacantBeds()).isNotNull();
        }

        Page page = authFlow.switchToRole(UserRole.ADMIN).page();
        assertThat(new AdtDashboardPage(page).open().isLoaded()).isTrue();
        assertThat(new BedOccupancyPage(page).open().isLoaded()).isTrue();
        assertThat(new AllAdmissionsPage(page).open().isLoaded()).isTrue();
    }

    @Test(groups = {"regression", "admission", "e2e"},
            description = "Full multi-role Self-Pay IP Admission -> Clinical -> Billing -> Final Discharge E2E")
    @Severity(SeverityLevel.BLOCKER)
    public void shouldCompleteSelfPayIpAdmissionThroughDischarge() {
        requireRoles(UserRole.ADMIN, UserRole.NURSE, UserRole.DOCTOR);
        requireMutationsAllowed();

        IpJourneyState state = orchestrator.executeAdmissionThroughDischarge(IpFlowConfig.load());
        assertThat(state.getPatient().getCorePatientId()).isNotNull();
        assertThat(state.getAdmission().getAdmissionId()).isNotNull();
        assertThat(state.isNursingAcknowledged()).isTrue();
        assertThat(state.isClinicalDischarged()).isTrue();
        assertThat(state.isDepartmentCleared()).isTrue();
        assertThat(state.isFinanciallySettled()).isTrue();
        assertThat(state.getInvoiceId()).isNotNull();
        assertThat(state.isFinalDischarged()).isTrue();
    }
}
