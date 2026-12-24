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
@Feature("IP Multi-Role Orders, Pharmacy & Discharge Lifecycle")
@Tag("e2e")
@Tag("ip-pharmacy-lifecycle")
@RequiresMutationAllowance
@RequiresRoles({UserRole.ADMIN, UserRole.NURSE, UserRole.DOCTOR, UserRole.PHARMACY})
class IpMultiRoleOrdersPharmacyDischargeE2ETest extends BaseTest {

    private final IpEndToEndOrchestrator orchestrator = new IpEndToEndOrchestrator();
    private final DischargeAndBillingFlow cleanupFlow = new DischargeAndBillingFlow();
    private boolean keepBedForManualRecording = false;

    @AfterEach
    void cleanupBedAllocation() {
        if (!keepBedForManualRecording) {
            cleanupFlow.releaseAllocatedBedIfNeeded(UserRole.ADMIN);
        }
    }

    @Test
    @Story("Multi-Role IP Orders -> Pharmacy Dispense -> EMAR Receive -> Summary Sign-Off -> Pharmacy Clearance -> Clinical Discharge -> Billing")
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("Full multi-role IP clinical + pharmacy lifecycle from Admission through Final Discharge")
    @Description("Chains existing Registration/Admission/Nurse Ack, recorded Doctor Orders, Pharmacy Dispensing, Doctor EMAR Receive & Discharge Summary Sign-Off, Pharmacy Clearance, Nurse Clinical Discharge/Dept Clearance, and existing Billing & Final Discharge.")
    void shouldCompleteMultiRoleOrdersPharmacyAndDischargeJourney() {
        keepBedForManualRecording = false;
        IpFlowConfig flowConfig = IpFlowConfig.load();
        IpJourneyState state = orchestrator.executeFullMultiRoleOrdersPharmacyToDischarge(flowConfig);

        assertThat(state.getPatient().getCorePatientId()).isNotNull();
        assertThat(state.getAdmission().getAdmissionId()).isNotNull();
        assertThat(state.isNursingAcknowledged()).isTrue();
        assertThat(state.isClinicalDischarged()).isTrue();
        assertThat(state.isDepartmentCleared()).isTrue();
        assertThat(state.isFinanciallySettled()).isTrue();
        assertThat(state.isFinalDischarged()).isTrue();
    }

    @Test
    @Tag("seed-billing")
    @DisplayName("Seed 1 IP patient ready in IP Open Bills (stops right before Billing)")
    void seedPatientReadyForBillingRecording() {
        keepBedForManualRecording = true;
        IpFlowConfig flowConfig = IpFlowConfig.load();
        IpJourneyState state = orchestrator.executeUpToBillingReady(flowConfig);

        System.out.println("============================================================");
        System.out.println(" PATIENT READY FOR BILLING RECORDING:");
        System.out.println("   Name        : " + state.getPatient().getFullName());
        System.out.println("   UHID / MPI  : " + state.getPatient().getMpi());
        System.out.println("   EncounterId : " + state.getAdmission().getEncounterId());
        System.out.println("   Bed         : " + state.getBed().getWardName() + " / " + state.getBed().getBedCode());
        System.out.println("============================================================");

        assertThat(state.getPatient().getCorePatientId()).isNotNull();
        assertThat(state.isClinicalDischarged()).isTrue();
    }
}
