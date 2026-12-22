package com.medvista.qa.ui.pages.billing;

import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.components.PrimeTableComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

/**
 * IP Bill Preparation workbench (#/adt/ip-billing/open-bills/orders/ip-bill-preparation).
 */
public class IpBillPreparationPage extends BasePage {

    private final Locator processBillBtn;
    private final Locator addPackageBtn;
    private final Locator addDiscountBtn;
    private final PrimeTableComponent itemsTable;

    public IpBillPreparationPage(Page page) {
        super(page);
        this.processBillBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Process Bill").setExact(false));
        this.addPackageBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Add Package").setExact(false));
        this.addDiscountBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Add Discount").setExact(false));
        this.itemsTable = new PrimeTableComponent(page);
    }

    public boolean isLoaded() {
        return currentUrl().contains("ip-bill-preparation") && processBillBtn.isVisible();
    }

    public IpBillPreparationPage openTab(String tabName) {
        Allure.step("Switch Bill Preparation tab to: " + tabName, () -> {
            page.getByText(tabName, new Page.GetByTextOptions().setExact(false)).first().click();
            waitForAngularSettled();
        });
        return this;
    }

    public void clickProcessBill() {
        Allure.step("Click Process Bill", () -> {
            processBillBtn.click();
            waitForAngularSettled();
        });
    }

    public boolean hasAddPackageAction() {
        return addPackageBtn.isVisible();
    }

    public boolean hasAddDiscountAction() {
        return addDiscountBtn.isVisible();
    }

    public IpBillPreparationPage openAdvanceTab() {
        openTab("Advance");
        waitForRouteHash("encounter-advance");
        return this;
    }

    public void openDiscountConfigurationDialog() {
        addDiscountBtn.click();
        dialog().waitForVisible();
    }

    public boolean isFinalizeOrProcessVisible() {
        Locator finalizeBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Finalize Bill").setExact(false));
        return processBillBtn.isVisible() || (finalizeBtn.count() > 0 && finalizeBtn.first().isVisible());
    }

    public PrimeTableComponent itemsTable() {
        return itemsTable;
    }
}
