package com.medvista.qa.ui.pages.adt;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Page;

/**
 * ADT Discharge Request queue (#/adt/discharge-request-approval/discharge-request-approval).
 */
public class DischargeRequestPage extends BasePage {

    private final PrimeTableComponent table;

    public DischargeRequestPage(Page page) {
        super(page);
        this.table = new PrimeTableComponent(page);
    }

    public DischargeRequestPage open() {
        navigateToRoute("dischargeRequest");
        table.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return currentUrl().contains("discharge-request-approval") && table.isVisible();
    }

    public PrimeTableComponent table() {
        return table;
    }
}
