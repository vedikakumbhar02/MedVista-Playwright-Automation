package com.medvista.qa.tests.modules.insurance;

import com.medvista.qa.api.models.IpJourneyState;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.flows.DischargeAndBillingFlow;
import com.medvista.qa.flows.IpInsuranceFlow;
import com.medvista.qa.testng.TestNgBaseTest;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("IP Insurance")
public class IpInsuranceModuleTest extends TestNgBaseTest {

    private final IpInsuranceFlow insuranceFlow = new IpInsuranceFlow();
    private final DischargeAndBillingFlow cleanupFlow = new DischargeAndBillingFlow();

    @AfterMethod(alwaysRun = true)
    public void cleanupBedIfAllocated() {
        cleanupFlow.releaseAllocatedBedIfNeeded(UserRole.ADMIN);
    }

    @Test(groups = {"regression", "insurance", "e2e"},
            description = "Full multi-role IP Insurance Admission -> Split Billing -> Final Discharge E2E")
    @Severity(SeverityLevel.BLOCKER)
    public void shouldCompleteInsuranceIpAdmissionThroughDischarge() {
        requireRoles(UserRole.ADMIN, UserRole.NURSE, UserRole.DOCTOR);
        requireMutationsAllowed();

        IpJourneyState state = insuranceFlow.executeInsuranceAdmissionThroughDischarge();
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
