package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Page;
import io.qameta.allure.Allure;

/**
 * Inpatient Nursing Dashboard (#/inpatient/in-patient).
 */
public class NursingDashboardPage extends BasePage {

    private final PrimeTableComponent patientTable;

    public NursingDashboardPage(Page page) {
        super(page);
        this.patientTable = new PrimeTableComponent(page);
    }

    public NursingDashboardPage open() {
        navigateToRoute("nursingDashboard");
        patientTable.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return currentUrl().contains("/inpatient/in-patient") && patientTable.isVisible();
    }

    public NursingDashboardPage filterByPatient(String query) {
        if (patientTable.containsRowWithText(query)) {
            return this;
        }
        topBar().searchTopFilter(query);
        patientTable.waitForLoaded();
        return this;
    }

    public ClinicalCaseSheetPage openPatientCaseSheet(String patientMatchText) {
        return Allure.step("Open Clinical Case Sheet for patient: " + patientMatchText, () -> {
            patientTable.clickRowActionButton(patientMatchText, "Select");
            ClinicalCaseSheetPage caseSheet = new ClinicalCaseSheetPage(page);
            caseSheet.waitUntilLoaded();
            return caseSheet;
        });
    }

    public PrimeTableComponent table() {
        return patientTable;
    }
}
