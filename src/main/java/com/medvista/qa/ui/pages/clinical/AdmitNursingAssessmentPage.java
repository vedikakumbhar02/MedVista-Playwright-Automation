package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Page;

/**
 * Admit Nursing Assessment queue (#/inpatient/clinical-admitnursing).
 */
public class AdmitNursingAssessmentPage extends BasePage {

    private final PrimeTableComponent table;

    public AdmitNursingAssessmentPage(Page page) {
        super(page);
        this.table = new PrimeTableComponent(page);
    }

    public AdmitNursingAssessmentPage open() {
        navigateToRoute("admitNursingAssessment");
        table.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return currentUrl().contains("/inpatient/clinical-admitnursing") && table.isVisible();
    }

    public PrimeTableComponent table() {
        return table;
    }
}
