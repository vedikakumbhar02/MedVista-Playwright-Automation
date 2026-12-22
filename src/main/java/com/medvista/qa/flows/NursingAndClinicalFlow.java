package com.medvista.qa.flows;

import com.medvista.qa.api.ApiClient;
import com.medvista.qa.api.AuthApiClient;
import com.medvista.qa.api.IpAdmissionApiClient;
import com.medvista.qa.api.IpClinicalApiClient;
import com.medvista.qa.api.models.IpJourneyState;
import com.medvista.qa.api.models.UserProfile;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.core.PlaywrightManager;
import com.medvista.qa.core.ScenarioContext;
import com.medvista.qa.security.CredentialProvider;
import com.medvista.qa.ui.pages.clinical.AdmitNursingAssessmentPage;
import com.medvista.qa.ui.pages.clinical.ClinicalCaseSheetPage;
import com.medvista.qa.ui.pages.clinical.NursingDashboardPage;
import com.medvista.qa.ui.pages.clinical.PendingAcknowledgementPage;
import io.qameta.allure.Allure;

/**
 * Coordinates Nursing Acknowledgement, Arrival Pending -> Admit Nursing Assessment -> Admitted,
 * and Clinical Workbench verification.
 */
public class NursingAndClinicalFlow {

    public void acknowledgeAndCompleteAdmissionViaApi(UserRole nurseRole) {
        requireMutationsAllowed();
        IpJourneyState state = ScenarioContext.journey();
        long admissionId = requireAdmissionId(state);
        String encounterId = state.getAdmission().getEncounterId();
        long encounterNum = Long.parseLong(encounterId);
        long patientId = state.getPatient().getCorePatientId();

        Allure.step("Acknowledge IP admission, submit nursing assessment & complete admission workflow", () -> {
            // Show Pending Acknowledgement queue in browser before moving patient to Arrival Pending
            try {
                new PendingAcknowledgementPage(PlaywrightManager.getPage()).open();
            } catch (Exception ignored) {
                // Non-fatal UI preview
            }
            try (ApiClient api = new ApiClient()) {
                AuthApiClient auth = new AuthApiClient(api);
                auth.login(nurseRole);
                String username = CredentialProvider.getRequired(nurseRole).getUsername();
                UserProfile profile = auth.getUserProfile(username);

                IpClinicalApiClient clinicalApi = new IpClinicalApiClient(api);
                clinicalApi.updateAdmissionStatus(admissionId, state.getBed(), username, profile.getCoreUserId(), false);

                // Show Admit Nursing Assessment queue in browser
                try {
                    new AdmitNursingAssessmentPage(PlaywrightManager.getPage()).open();
                } catch (Exception ignored) {
                    // Non-fatal UI preview
                }

                clinicalApi.submitAdmitNursingAssessment(
                        admissionId, encounterId, patientId, profile.getCoreUserId(), state.getBed().getWardName());
                clinicalApi.updateAdmissionStatus(admissionId, state.getBed(), username, profile.getCoreUserId(), true);
                new IpAdmissionApiClient(api).markAdmissionProcessComplete(admissionId, encounterNum);
                state.setNursingAcknowledged(true);
            }
        });
    }

    public ClinicalCaseSheetPage openPatientCaseSheetInUi(String patientMatchText) {
        return Allure.step("Open patient Case Sheet from Nursing Dashboard", () -> {
            NursingDashboardPage dashboard = new NursingDashboardPage(PlaywrightManager.getPage()).open();
            dashboard.filterByPatient(patientMatchText);
            return dashboard.openPatientCaseSheet(patientMatchText);
        });
    }

    private static long requireAdmissionId(IpJourneyState state) {
        if (state.getAdmission().getAdmissionId() == null) {
            throw new IllegalStateException("AdmissionId is missing in ScenarioContext.journey()");
        }
        return state.getAdmission().getAdmissionId();
    }

    private static void requireMutationsAllowed() {
        if (!ConfigManager.getInstance().isMutationsAllowed()) {
            throw new IllegalStateException("Refusing mutating clinical action because allowMutations=false.");
        }
    }
}
