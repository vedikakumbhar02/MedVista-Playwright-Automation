package com.medvista.qa.tests.e2e;

import com.medvista.qa.api.models.IpJourneyState;
import com.medvista.qa.config.IpFlowConfig;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.extensions.BaseTest;
import com.medvista.qa.extensions.RequiresMutationAllowance;
import com.medvista.qa.extensions.RequiresRoles;
import com.medvista.qa.flows.DischargeAndBillingFlow;
import com.medvista.qa.flows.IpEndToEndOrchestrator;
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
@Feature("IP Admission to Final Discharge Lifecycle")
@Tag("e2e")
@Tag("ip-lifecycle")
@RequiresMutationAllowance
@RequiresRoles({UserRole.ADMIN, UserRole.NURSE, UserRole.DOCTOR})
class IpAdmissionToDischargeE2ETest extends BaseTest {

    private final IpEndToEndOrchestrator orchestrator = new IpEndToEndOrchestrator();
    private final DischargeAndBillingFlow cleanupFlow = new DischargeAndBillingFlow();

    @AfterEach
    void cleanupBedAllocation() {
        cleanupFlow.releaseAllocatedBedIfNeeded(UserRole.ADMIN);
    }

    @Test
    @Story("Multi-Role IP Admission through Final Discharge")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("Full multi-role IP lifecycle: Register -> Admit -> Nursing -> Clinical Discharge -> Billing -> Final Discharge")
    @Description("Executes the complete multi-actor IP Admission-to-Discharge workflow with role-isolated storage states and hybrid API/UI orchestration.")
    void shouldCompleteFullIpAdmissionThroughDischargeJourney() {
        IpFlowConfig flowConfig = IpFlowConfig.load();
        IpJourneyState state = orchestrator.executeAdmissionThroughDischarge(flowConfig);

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
