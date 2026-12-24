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
    private final ClinicalOrdersAndPharmacyFlow ordersAndPharmacyFlow = new ClinicalOrdersAndPharmacyFlow();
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

    /**
     * Reusable prefix flow: Express Registration -> Vacant Bed & IP Admission -> Nurse Acknowledgement.
     */
    public IpJourneyState executeAdmissionThroughNurseAcknowledgement(UserRole admissionRole, IpFlowConfig flowConfig) {
        return Allure.step("Execute IP Registration -> Admission -> Nurse Acknowledgement", () -> {
            authFlow.switchToRole(admissionRole);
            PatientRecord patient = registrationFlow.registerPatientViaUi();
            BedInfo vacantBed = admissionFlow.findFirstVacantBedViaApi(admissionRole, flowConfig);
            admissionFlow.admitPatientViaUi(
                    patient, vacantBed, flowConfig.getPhysicianQuery(), flowConfig.getPhysicianDisplay());

            authFlow.switchToRole(UserRole.NURSE);
            clinicalFlow.acknowledgeAndCompleteAdmissionViaApi(UserRole.NURSE);
            clinicalFlow.openPatientCaseSheetInUi(patient.getFirstName());
            return ScenarioContext.journey();
        });
    }

    /**
     * Runs the multi-role clinical + pharmacy lifecycle up to Nurse Clinical Discharge & Dept Clearance,
     * stopping right before Admin Billing so a patient is ready in IP Open Bills.
     */
    public IpJourneyState executeUpToBillingReady(IpFlowConfig flowConfig) {
        return Allure.step("Execute Multi-Role IP Lifecycle up to Billing Ready", () -> {
            IpJourneyState state = executeAdmissionThroughNurseAcknowledgement(UserRole.ADMIN, flowConfig);
            String patientQuery = state.getPatient().getLastName();

            ordersAndPharmacyFlow.placeDoctorOrdersInUi(
                    UserRole.DOCTOR,
                    patientQuery,
                    ClinicalOrdersAndPharmacyFlow.DEFAULT_MEDICATIONS,
                    ClinicalOrdersAndPharmacyFlow.DEFAULT_FREQUENCY,
                    ClinicalOrdersAndPharmacyFlow.DEFAULT_LAB_ORDERS,
                    ClinicalOrdersAndPharmacyFlow.DEFAULT_RADIOLOGY_ORDERS);

            ordersAndPharmacyFlow.dispenseMedicationInPharmacyUi(
                    UserRole.PHARMACY,
                    patientQuery,
                    ClinicalOrdersAndPharmacyFlow.DEFAULT_DISPENSE_MEDICATION);

            ordersAndPharmacyFlow.receiveMedicationAsDoctorInUi(UserRole.DOCTOR, patientQuery);
            ordersAndPharmacyFlow.reconcileAndSignOffDischargeAsDoctorInUi(UserRole.DOCTOR, patientQuery);
            ordersAndPharmacyFlow.completePharmacyDepartmentClearanceInUi(UserRole.PHARMACY, patientQuery, "Cleared for discharge");
            ordersAndPharmacyFlow.completeNurseClinicalDischargeAndClearanceInUi(UserRole.NURSE, patientQuery);
            dischargeFlow.completeAllDepartmentClearancesOnlyViaApi(UserRole.ADMIN, flowConfig);
            authFlow.switchToRole(UserRole.DOCTOR);
            dischargeFlow.completeClinicalDischargeAndMoveToDnfb(UserRole.DOCTOR, patientQuery);
            return ScenarioContext.journey();
        });
    }

    /**
     * Full multi-role IP lifecycle incorporating recorded UI segments:
     * Registration/Admission (existing) -> Nurse Ack (existing) ->
     * Doctor Orders -> Pharmacy Dispense -> Doctor EMAR Receive ->
     * Doctor Order Reconciliation & Discharge Summary Sign-Off ->
     * Pharmacy Clearance -> Nurse Clinical Discharge & Dept Clearance ->
     * Billing & Final Discharge (existing).
     */
    public IpJourneyState executeFullMultiRoleOrdersPharmacyToDischarge(IpFlowConfig flowConfig) {
        return Allure.step("Execute Multi-Role IP Orders + Pharmacy + Clinical Discharge + UI Billing/Payment + Final Discharge E2E", () -> {
            IpJourneyState state = executeUpToBillingReady(flowConfig);
            String patientQuery = state.getPatient().getLastName();

            // Stage 9 (Admin): Full UI DNFB -> Open Orders -> Draft Invoice -> Payment -> Final Bill
            authFlow.switchToRole(UserRole.ADMIN);
            dischargeFlow.completeDnfbBillingAndPaymentInUi(patientQuery);

            // Stage 10 (Doctor): Final Discharge Completion UI (Checklist -> Bed Vacant -> Submit)
            ordersAndPharmacyFlow.completeDoctorFinalDischargeInUi(UserRole.DOCTOR, patientQuery);
            state.setFinalDischarged(true);

            return ScenarioContext.journey();
        });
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
