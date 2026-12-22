package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/**
 * Discharge Tracker (#/inpatient/dischargetracker) covering the three lifecycle tabs:
 * Clinical Discharge Tracker, Department Clearance Tracker, and Final Discharge Tracker.
 */
public class DischargeTrackerPage extends BasePage {

    private final PrimeTableComponent table;

    public DischargeTrackerPage(Page page) {
        super(page);
        this.table = new PrimeTableComponent(page);
    }

    public DischargeTrackerPage open() {
        navigateToRoute("dischargeTracker");
        table.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return currentUrl().contains("/inpatient/dischargetracker") && table.isVisible();
    }

    public DischargeTrackerPage openClinicalDischargeTab() {
        page.locator("[role='tab'], a, button, li, span")
                .filter(new com.microsoft.playwright.Locator.FilterOptions().setHasText("Clinical Discharge Tracker"))
                .first().click();
        table.waitForLoaded();
        return this;
    }

    public DischargeTrackerPage openDepartmentClearanceTab() {
        page.locator("[role='tab'], a, button, li, span")
                .filter(new com.microsoft.playwright.Locator.FilterOptions().setHasText("Department Clearance Tracker"))
                .first().click();
        table.waitForLoaded();
        return this;
    }

    public DischargeTrackerPage openFinalDischargeTab() {
        page.locator("[role='tab'], a, button, li, span")
                .filter(new com.microsoft.playwright.Locator.FilterOptions().setHasText("Final Discharge Tracker"))
                .first().click();
        table.waitForLoaded();
        return this;
    }

    public DischargeTrackerPage searchPatientIfNeeded(String patientMatchText) {
        if (patientMatchText == null || patientMatchText.isBlank()) {
            return this;
        }
        try {
            if (!table.containsRowWithText(patientMatchText)) {
                topBar().searchTopFilter(patientMatchText);
                table.waitForLoaded();
            }
        } catch (Exception ignored) {
            // Best-effort filter for visual display
        }
        return this;
    }

    public void openDischargeCaseSheetForRow(String patientMatchText) {
        table.clickRowActionButton(patientMatchText, "Select");
        waitForRouteHash("discharge/order-reconcillation");
    }

    public void openClinicalDischargeSubTab() {
        page.locator("a, [role='menuitem'], span")
                .filter(new com.microsoft.playwright.Locator.FilterOptions().setHasText("Clinical Discharge"))
                .first().click();
        waitForRouteHash("discharge/clinical-discharge");
    }

    public PrimeTableComponent table() {
        return table;
    }
}
