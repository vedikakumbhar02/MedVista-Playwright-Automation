package com.medvista.qa.ui.components;

import com.medvista.qa.ui.base.BaseComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitForSelectorState;

import java.util.ArrayList;
import java.util.List;

/**
 * Wrapper around PrimeNG &lt;p-toast&gt; notifications observed in MedVista HIS.
 */
public class PrimeToastComponent extends BaseComponent {

    public PrimeToastComponent(Page page) {
        super(page, page.locator("p-toast .p-toast-message"));
    }

    public String waitForNextMessageText() {
        root.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        return root.first().innerText().trim();
    }

    public List<String> visibleMessages() {
        List<String> messages = new ArrayList<>();
        int count = root.count();
        for (int i = 0; i < count; i++) {
            Locator msg = root.nth(i);
            if (msg.isVisible()) {
                messages.add(msg.innerText().trim());
            }
        }
        return messages;
    }

    public boolean hasErrorToast() {
        Locator errorToasts = page.locator("p-toast .p-toast-message-error");
        return errorToasts.count() > 0 && errorToasts.first().isVisible();
    }

    public void dismissAll() {
        Locator closeBtns = page.locator("p-toast .p-toast-icon-close");
        while (closeBtns.count() > 0 && closeBtns.first().isVisible()) {
            closeBtns.first().click();
        }
    }
}
