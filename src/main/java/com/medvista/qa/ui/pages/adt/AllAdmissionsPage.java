package com.medvista.qa.ui.pages.adt;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/**
 * All Admitted Patients list (#/adt/admission/all-admissions).
 */
public class AllAdmissionsPage extends BasePage {

    private final Locator heading;
    private final Locator newAdmissionBtn;
    private final Locator refreshBtn;
    private final PrimeTableComponent admissionsTable;

    public AllAdmissionsPage(Page page) {
        super(page);
        this.heading = page.locator("h1").filter(new Locator.FilterOptions().setHasText("All Admitted Patients"));
        this.newAdmissionBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("New Admission"));
        this.refreshBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Refresh"));
        this.admissionsTable = new PrimeTableComponent(page);
    }

    public AllAdmissionsPage open() {
        navigateToRoute("allAdmissions");
        heading.waitFor();
        admissionsTable.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return heading.isVisible() && newAdmissionBtn.isVisible();
    }

    public AdmissionPatientSearchPage clickNewAdmission() {
        newAdmissionBtn.click();
        waitForRouteHash("admission-patient-search");
        return new AdmissionPatientSearchPage(page);
    }

    public AllAdmissionsPage refresh() {
        refreshBtn.click();
        admissionsTable.waitForLoaded();
        return this;
    }

    public PrimeTableComponent table() {
        return admissionsTable;
    }
}
