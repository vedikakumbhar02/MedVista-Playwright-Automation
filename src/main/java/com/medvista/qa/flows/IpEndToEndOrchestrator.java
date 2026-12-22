package com.medvista.qa.flows;

import com.medvista.qa.api.models.AdmissionRecord;
import com.medvista.qa.api.models.BedInfo;
import com.medvista.qa.api.models.IpJourneyState;
import com.medvista.qa.api.models.PatientRecord;
import com.medvista.qa.config.IpFlowConfig;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.core.ScenarioContext;
import io.qameta.allure.Allure;

/**
 * High-level orchestrator chaining multi-role IP Admission-to-Discharge journeys.
 */
public class IpEndToEndOrchestrator {

    private final AuthFlow authFlow = new AuthFlow();
    private final PatientRegistrationFlow registrationFlow = new PatientRegistrationFlow();
    private final IpAdmissionFlow admissionFlow = new IpAdmissionFlow();
    private final NursingAndClinicalFlow clinicalFlow = new NursingAndClinicalFlow();
    private final DischargeAndBillingFlow dischargeFlow = new DischargeAndBillingFlow();

    public IpJourneyState executeAdmissionThroughDischarge() {
        return executeAdmissionThroughDischarge(IpFlowConfig.load());
    }

    public IpJourneyState executeAdmissionThroughDischarge(IpFlowConfig flowConfig) {
        return executeAdmissionThroughDischarge(flowConfig, flowConfig.getPhysicianQuery(), flowConfig.getPhysicianDisplay());
    }

    public IpJourneyState executeAdmissionThroughDischarge(String physicianSearch, String physicianDisplayName) {
        return executeAdmissionThroughDischarge(IpFlowConfig.load(), physicianSearch, physicianDisplayName);
    }

    private IpJourneyState executeAdmissionThroughDischarge(IpFlowConfig flowConfig,
                                                            String physicianSearch, String physicianDisplayName) {
        return Allure.step("Execute Multi-Role IP Admission -> Clinical -> Billing -> Final Discharge E2E", () -> {
            // 1. Front Desk / Admin: Register patient & admit to vacant bed
            authFlow.switchToRole(UserRole.ADMIN);
            PatientRecord patient = registrationFlow.registerPatientViaUi();
            BedInfo vacantBed = admissionFlow.findFirstVacantBedViaApi(UserRole.ADMIN, flowConfig);
            AdmissionRecord admission = admissionFlow.admitPatientViaUi(
                    patient, vacantBed, physicianSearch, physicianDisplayName);

            // 2. Nurse: Acknowledge admission & verify patient appears in Clinical Case Sheet
            authFlow.switchToRole(UserRole.NURSE);
            clinicalFlow.acknowledgeAndCompleteAdmissionViaApi(UserRole.NURSE);
            clinicalFlow.openPatientCaseSheetInUi(patient.getFirstName());

            // 3. Doctor: Order reconciliation & clinical discharge -> Discharge Order Ready to Bill
            authFlow.switchToRole(UserRole.DOCTOR);
            dischargeFlow.performClinicalDischargeViaApi(UserRole.DOCTOR);
            dischargeFlow.markReadyToBillInUi(patient.getFirstName());

            // 4. Billing / Admin: Verify Billing Queue, Department Clearance, Billing & Final Discharge
            authFlow.switchToRole(UserRole.ADMIN);
            dischargeFlow.verifyBillingQueueInUi(patient.getFirstName());
            dischargeFlow.completeDepartmentClearanceAndFinalDischargeViaApi(UserRole.ADMIN, flowConfig);
            dischargeFlow.verifyFinalDischargedPatientInUi(patient.getFirstName(), flowConfig);

            return ScenarioContext.journey();
        });
    }
}
