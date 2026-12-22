package com.medvista.qa.tests.e2e;

import com.medvista.qa.api.models.IpJourneyState;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.extensions.BaseTest;
import com.medvista.qa.extensions.RequiresMutationAllowance;
import com.medvista.qa.extensions.RequiresRoles;
import com.medvista.qa.flows.DischargeAndBillingFlow;
import com.medvista.qa.flows.IpInsuranceFlow;
import io.qameta.allure.Description;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.qameta.allure.Story;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("MedVista HIS")
@Feature("IP Insurance Admission to Final Discharge Lifecycle")
@Tag("e2e")
@Tag("insurance")
@Tag("ip-lifecycle")
@RequiresMutationAllowance
@RequiresRoles({UserRole.ADMIN, UserRole.NURSE, UserRole.DOCTOR})
class IpInsuranceAdmissionToDischargeE2ETest extends BaseTest {

    private final IpInsuranceFlow insuranceFlow = new IpInsuranceFlow();
    private final DischargeAndBillingFlow cleanupFlow = new DischargeAndBillingFlow();

    @AfterEach
    void cleanupBedAllocation() {
        cleanupFlow.releaseAllocatedBedIfNeeded(UserRole.ADMIN);
    }

    @Test
    @Story("Multi-Role IP Insurance Admission through Final Discharge (Patient + Insurance Split)")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("Full multi-role IP Insurance lifecycle: Register -> Admit (Insurance) -> Nursing -> Clinical Discharge -> Patient+Insurance Split Billing -> Final Discharge")
    @Description("Executes the standalone multi-actor IP Insurance Admission-to-Discharge workflow with Payer Type = Insurance, 10 cheapest billable services, Patient + Insurance split authorization, Insurance department clearance, and Final Bill verification.")
    void shouldCompleteFullIpInsuranceAdmissionThroughDischargeJourney() {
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
