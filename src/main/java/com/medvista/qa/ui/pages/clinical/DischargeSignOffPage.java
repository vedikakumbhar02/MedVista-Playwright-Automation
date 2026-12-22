package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Page;

/**
 * Clinical Station Discharge Sign Off (#/inpatient/dischargesignoff) and
 * Discharge Initiated (#/inpatient/ip-pending-discharge) queues.
 */
public class DischargeSignOffPage extends BasePage {

    private final PrimeTableComponent table;

    public DischargeSignOffPage(Page page) {
        super(page);
        this.table = new PrimeTableComponent(page);
    }

    public DischargeSignOffPage open() {
        navigateToRoute("dischargeSignOff");
        table.waitForLoaded();
        return this;
    }

    public DischargeSignOffPage openDischargeApprovalSummary() {
        runAndWaitForApi("/ipd-clinical/dashboard/list", () -> navigateToRoute("dischargeApprovalSummary"));
        table.waitForLoaded();
        return this;
    }

    public DischargeSignOffPage filterDischargeApprovalSummary(String dischargeType, String patientOrUhid) {
        page.locator("app-topbar span.custom-button .pi-caret-down, app-topbar .pi-caret-down").first().click();
        var panel = page.locator("lib-search-discharge-summary");
        panel.waitFor();
        if (dischargeType != null && !dischargeType.isBlank()) {
            dropdown().selectByTriggerWithFallback(
                    panel.locator("p-dropdown[formcontrolname='selectedType']").first(),
                    dischargeType, "Final Discharge", "Discharged");
        }
        if (patientOrUhid != null && !patientOrUhid.isBlank()) {
            panel.locator("input[formcontrolname='patientName']").fill(patientOrUhid);
        }
        runAndWaitForApi("/ipd-clinical/dashboard/list", () ->
                panel.locator("button:has-text('Search')").first().click());
        table.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return currentUrl().contains("/inpatient/dischargesignoff");
    }

    public PrimeTableComponent table() {
        return table;
    }
}
