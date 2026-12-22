package com.medvista.qa.ui.components;

import com.medvista.qa.ui.base.BaseComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;

import java.util.ArrayList;
import java.util.List;

/**
 * Wrapper around PrimeNG &lt;p-table&gt; grids across ADT, Clinical Station, and IP Billing screens.
 */
public class PrimeTableComponent extends BaseComponent {

    public PrimeTableComponent(Page page) {
        this(page, page.locator("p-table:visible").first());
    }

    public PrimeTableComponent(Page page, Locator tableRoot) {
        super(page, tableRoot);
    }

    public void waitForLoaded() {
        waitForVisible();
        Locator loading = root.locator(".p-datatable-loading-overlay");
        if (loading.count() > 0 && loading.first().isVisible()) {
            loading.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
        }
    }

    public List<String> headers() {
        waitForLoaded();
        List<String> cols = new ArrayList<>();
        Locator ths = root.locator("thead th");
        int count = ths.count();
        for (int i = 0; i < count; i++) {
            cols.add(ths.nth(i).innerText().trim());
        }
        return cols;
    }

    public int rowCount() {
        waitForLoaded();
        Locator rows = root.locator("tbody tr");
        int count = rows.count();
        if (count == 1 && rows.first().innerText().toLowerCase().contains("no records")) {
            return 0;
        }
        return count;
    }

    public Locator rowContaining(String text) {
        waitForLoaded();
        return root.locator("tbody tr").filter(new Locator.FilterOptions().setHasText(text)).first();
    }

    public boolean containsRowWithText(String text) {
        waitForLoaded();
        return root.locator("tbody tr").filter(new Locator.FilterOptions().setHasText(text)).count() > 0;
    }

    public void clickRowActionButton(String rowMatchText, String buttonName) {
        new SidebarMenuComponent(page).ensureCollapsedAndMovePointerClear();
        Locator row = rowContaining(rowMatchText);
        row.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        row.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(buttonName).setExact(false))
                .first()
                .click();
    }

    public void selectRowCheckbox(String rowMatchText) {
        Locator row = rowContaining(rowMatchText);
        row.locator("input[type='checkbox'], .p-checkbox-box").first().click();
    }
}
