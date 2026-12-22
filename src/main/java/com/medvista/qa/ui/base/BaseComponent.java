package com.medvista.qa.ui.base;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.WaitForSelectorState;

/**
 * Base abstraction for reusable Angular/PrimeNG UI widgets scoped to a root Locator.
 */
public abstract class BaseComponent {

    protected final Page page;
    protected final Locator root;

    protected BaseComponent(Page page, Locator root) {
        this.page = page;
        this.root = root;
    }

    public Locator root() {
        return root;
    }

    public boolean isVisible() {
        return root.isVisible();
    }

    public void waitForVisible() {
        root.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
    }

    public void waitForHidden() {
        root.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
    }
}
