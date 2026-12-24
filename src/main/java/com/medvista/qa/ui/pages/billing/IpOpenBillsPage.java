package com.medvista.qa.ui.pages.billing;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

/**
 * ADT IP Billing - In-Progress / Open Bills queue (#/adt/ip-billing/open-bills)
 * plus navigation helpers for DNFB, Draft Invoices, and Final Discharge Pending.
 */
public class IpOpenBillsPage extends BasePage {

    private final Locator heading;
    private final Locator refreshBtn;
    private final PrimeTableComponent table;

    public IpOpenBillsPage(Page page) {
        super(page);
        this.heading = page.getByText("Open Bills", new Page.GetByTextOptions().setExact(false)).first();
        this.refreshBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Refresh"));
        this.table = new PrimeTableComponent(page);
    }

    public IpOpenBillsPage open() {
        navigateToRoute("ipOpenBills");
        heading.waitFor();
        table.waitForLoaded();
        return this;
    }

    public IpOpenBillsPage openDnfb() {
        navigateToRoute("ipDnfb");
        table.waitForLoaded();
        return this;
    }

    public IpOpenBillsPage openDraftInvoices() {
        navigateToRoute("ipDraftInvoices");
        table.waitForLoaded();
        return this;
    }

    public IpOpenBillsPage openFinalDischargePending() {
        navigateToRoute("ipFinalDischargePending");
        table.waitForLoaded();
        return this;
    }

    public boolean isLoaded() {
        return heading.isVisible() && table.isVisible();
    }

    public IpBillPreparationPage continueBillForPatient(String patientMatchText) {
        return Allure.step("Open IP Bill Preparation for: " + patientMatchText, () -> {
            Locator row = page.locator("p-table:visible").first()
                    .locator("tbody tr")
                    .filter(new Locator.FilterOptions().setHasText(patientMatchText))
                    .first();
            row.waitFor(new Locator.WaitForOptions().setTimeout(10_000));
            Locator rowContinue = row.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName("Continue").setExact(false)).first();
            if (rowContinue.count() > 0 && rowContinue.isVisible()) {
                rowContinue.click();
            } else {
                // DNFB and Draft Invoices select the row first, then enable the top/bottom Continue button
                row.click();
                waitForAngularSettled();
                page.getByRole(AriaRole.BUTTON,
                        new Page.GetByRoleOptions().setName("Continue").setExact(false)).first().click();
            }
            waitForAngularSettled();
            return new IpBillPreparationPage(page);
        });
    }

    public IpOpenBillsPage refresh() {
        refreshBtn.click();
        table.waitForLoaded();
        return this;
    }

    public PrimeTableComponent table() {
        return table;
    }
}
