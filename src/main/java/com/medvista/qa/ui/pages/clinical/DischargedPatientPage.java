package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Page;

/**
 * Discharge Initiated (#/inpatient/ip-pending-discharge), Discharged Patient (#/inpatient/ip-discharge),
 * and Discharge Bed Status (#/inpatient/dischargebedstatus) screens.
 */
public class DischargedPatientPage extends BasePage {

    private final PrimeTableComponent table;

    public DischargedPatientPage(Page page) {
        super(page);
        this.table = new PrimeTableComponent(page);
    }

    public DischargedPatientPage openDischargedPatients() {
        runAndWaitForApi("/ipd-clinical/dashboard/list", () -> navigateToRoute("dischargedPatient"));
        table.waitForLoaded();
        return this;
    }

    public DischargedPatientPage openDischargeInitiated() {
        navigateToRoute("dischargeInitiated");
        table.waitForLoaded();
        return this;
    }

    public DischargedPatientPage openDischargeBedStatus() {
        navigateToRoute("dischargeBedStatus");
        table.waitForLoaded();
        return this;
    }

    public PrimeTableComponent table() {
        return table;
    }
}
