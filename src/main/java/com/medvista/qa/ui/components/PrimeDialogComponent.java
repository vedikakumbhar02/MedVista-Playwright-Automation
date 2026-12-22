package com.medvista.qa.ui.components;

import com.medvista.qa.ui.base.BaseComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;

/**
 * Wrapper around PrimeNG &lt;p-dialog&gt; modals ([role="dialog"]).
 */
public class PrimeDialogComponent extends BaseComponent {

    public PrimeDialogComponent(Page page) {
        super(page, page.locator(".p-dialog[role='dialog'], [role='dialog'].p-dialog").last());
    }

    public String title() {
        waitForVisible();
        Locator header = root.locator(".p-dialog-title");
        return header.count() > 0 ? header.first().innerText().trim() : "";
    }

    public void clickActionButton(String buttonLabel) {
        waitForVisible();
        root.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(buttonLabel).setExact(false))
                .first()
                .click();
    }

    public void closeByHeaderIcon() {
        if (isVisible()) {
            Locator closeBtn = root.locator(".p-dialog-header-close, button[aria-label='Close']");
            if (closeBtn.count() > 0) {
                closeBtn.first().click();
                waitForHidden();
            }
        }
    }

    public void waitClosed() {
        root.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
    }
}
