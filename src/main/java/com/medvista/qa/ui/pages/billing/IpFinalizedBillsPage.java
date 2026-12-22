package com.medvista.qa.ui.pages.billing;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

/**
 * Finalized IP Bills queue (#/adt/ip-billing/ip/finalized-bills).
 */
public class IpFinalizedBillsPage extends BasePage {

    private final Locator heading;
    private final Locator refreshBtn;
    private final PrimeTableComponent table;

    public IpFinalizedBillsPage(Page page) {
        super(page);
        this.heading = page.locator(".layout-content, .layout-main, main")
                .getByText("Finalized Bills", new Locator.GetByTextOptions().setExact(false)).first();
        this.refreshBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Refresh").setExact(false));
        this.table = new PrimeTableComponent(page);
    }

    public IpFinalizedBillsPage open() {
        com.microsoft.playwright.Response res = runAndWaitForApi("/ipd/ip/finalized/bills",
                () -> navigateToRoute("ipFinalBills"));
        log.info("Finalized Bills live request URL: {} -> HTTP {}", res.url(), res.status());
        heading.waitFor();
        table.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return heading.isVisible() && table.isVisible();
    }

    public IpFinalizedBillsPage refresh() {
        refreshBtn.click();
        table.waitForLoaded();
        return this;
    }

    public PrimeTableComponent table() {
        return table;
    }
}
