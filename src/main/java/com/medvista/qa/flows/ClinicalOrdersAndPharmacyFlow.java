package com.medvista.qa.flows;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.core.ScenarioContext;
import com.medvista.qa.ui.pages.clinical.ClinicalCaseSheetPage;
import com.medvista.qa.ui.pages.clinical.NursingDashboardPage;
import com.medvista.qa.ui.pages.clinical.PhysicianDashboardPage;
import com.medvista.qa.ui.pages.pharmacy.PharmacyWorkbenchPage;
import io.qameta.allure.Allure;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Orchestrates the recorded multi-role Clinical Orders, Pharmacy Dispensing/Clearance,
 * Doctor EMAR Receive & Discharge Summary Sign-Off, and Nurse Clinical Discharge/Dept Clearance UI flows.
 */
public class ClinicalOrdersAndPharmacyFlow {

    public static final List<String> DEFAULT_MEDICATIONS = Arrays.asList(
            "Acidale Tab",
            "Paracip 500 Tablet"
    );
    public static final String DEFAULT_FREQUENCY = "2 Times Per Day (BID)";
    public static final List<String> DEFAULT_LAB_ORDERS = Arrays.asList("CBC", "CREATININE");
    public static final List<String> DEFAULT_RADIOLOGY_ORDERS = Collections.singletonList("INTERNAL MRI KUB");
    public static final String DEFAULT_DISPENSE_MEDICATION = "Paracip 500 Tablet";

    public static final List<String> DEFAULT_PENDING_DEPARTMENTS = Arrays.asList(
            "Lab", "Radiology", "Haemodialysis", "OT", "Insurance"
    );
    public static final List<String> DEFAULT_CLEARANCE_CHECKLIST = Arrays.asList(
            "Order reconciliation completed:",
            "Discharge medication orders placed:",
            "No nursing activity pending:",
            "Discharge summary completed:",
            "Pharmacy returns completed:",
            "All actions required for Patient Discharge completed:",
            "All chargeable items are included in Patient Bill:",
            "Patient is cleared for Financial Discharge:"
    );

    private final AuthFlow authFlow = new AuthFlow();

    public void placeDoctorOrdersInUi(UserRole doctorRole, String patientMatchText,
                                      List<String> medications, String frequency,
                                      List<String> labOrders, List<String> radiologyOrders) {
        Allure.step("Doctor places Medication, Lab, and Radiology orders for: " + patientMatchText, () -> {
            authFlow.switchToRole(doctorRole);
            ClinicalCaseSheetPage caseSheet = new PhysicianDashboardPage(PlaywrightManager.getPage())
                    .openFromHome()
                    .openPatientCaseSheet(patientMatchText);
            caseSheet.placeMedicationOrders(medications, frequency);
            caseSheet.placeLabOrders(labOrders);
            caseSheet.placeRadiologyOrders(radiologyOrders);
            caseSheet.submitOrderBasket();
        });
    }

    public void dispenseMedicationInPharmacyUi(UserRole pharmacyRole, String patientMatchText, String medicationName) {
        Allure.step("Pharmacy screens, picks/packs, verifies, and transfers medication for: " + patientMatchText, () -> {
            authFlow.switchToRole(pharmacyRole);
            new PharmacyWorkbenchPage(PlaywrightManager.getPage())
                    .dispenseMedicationForPatient(patientMatchText, medicationName);
        });
    }

    public void receiveMedicationAsDoctorInUi(UserRole doctorRole, String patientMatchText) {
        Allure.step("Doctor receives dispensed pharmacy indent via EMAR for: " + patientMatchText, () -> {
            authFlow.switchToRole(doctorRole);
            new PhysicianDashboardPage(PlaywrightManager.getPage())
                    .openFromHome()
                    .openPatientCaseSheet(patientMatchText)
                    .receivePharmacyIndentViaEmar();
        });
    }

    public void reconcileAndSignOffDischargeAsDoctorInUi(UserRole doctorRole, String patientMatchText) {
        Allure.step("Doctor reconciles orders and signs off Discharge Summary for: " + patientMatchText, () -> {
            authFlow.switchToRole(doctorRole);
            ClinicalCaseSheetPage caseSheet = new PhysicianDashboardPage(PlaywrightManager.getPage())
                    .openFromHome()
                    .openPatientCaseSheet(patientMatchText);
            caseSheet.reconcileOrdersForDischarge();
            caseSheet.completeAndSignOffDischargeSummary();
        });
    }

    public void completePharmacyDepartmentClearanceInUi(UserRole pharmacyRole, String patientMatchText, String cancelReason) {
        Allure.step("Pharmacy completes Department Clearance for: " + patientMatchText, () -> {
            authFlow.switchToRole(pharmacyRole);
            new PharmacyWorkbenchPage(PlaywrightManager.getPage())
                    .completeDepartmentClearanceForPatient(patientMatchText, cancelReason);
        });
    }

    public void completeNurseClinicalDischargeAndClearanceInUi(UserRole nurseRole, String patientMatchText) {
        Allure.step("Nurse intimates discharge, initiates clinical discharge, and completes Dept Clearance", () -> {
            authFlow.switchToRole(nurseRole);
            ClinicalCaseSheetPage caseSheet = new NursingDashboardPage(PlaywrightManager.getPage())
                    .open()
                    .filterByPatient(patientMatchText)
                    .openPatientCaseSheet(patientMatchText);
            caseSheet.intimateAndInitiateClinicalDischarge("Automated discharge intimation", "Discharge to Home");
            caseSheet.completeDepartmentClearanceInUi(DEFAULT_PENDING_DEPARTMENTS, DEFAULT_CLEARANCE_CHECKLIST);
            ScenarioContext.journey().setClinicalDischarged(true);
            ScenarioContext.journey().setDepartmentCleared(true);
        });
    }

    public void completeDoctorFinalDischargeInUi(UserRole doctorRole, String patientMatchText) {
        Allure.step("Doctor completes Final Discharge Completion (Checklist + Bed Vacant) in UI", () -> {
            authFlow.switchToRole(doctorRole);
            new PhysicianDashboardPage(PlaywrightManager.getPage())
                    .openFromHome()
                    .openPatientCaseSheet(patientMatchText)
                    .completeFinalDischargeInUi("Automated final discharge completed");
            ScenarioContext.journey().setFinalDischarged(true);
        });
    }
}
