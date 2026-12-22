package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Page;

/**
 * Inpatient Pending Acknowledgement queue (#/inpatient/ack-pending).
 */
public class PendingAcknowledgementPage extends BasePage {

    private final PrimeTableComponent table;

    public PendingAcknowledgementPage(Page page) {
        super(page);
        this.table = new PrimeTableComponent(page);
    }

    public PendingAcknowledgementPage open() {
        navigateToRoute("pendingAcknowledgement");
        table.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return currentUrl().contains("/inpatient/ack-pending") && table.isVisible();
    }

    public PrimeTableComponent table() {
        return table;
    }
}
