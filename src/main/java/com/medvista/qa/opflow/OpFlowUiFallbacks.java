package com.medvista.qa.opflow;

import com.medvista.qa.ui.components.PrimeDropdownComponent;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.regex.Pattern;

/**
 * Layer 4 (Resilient UI Fallback Selection) helper for all OP Flow page objects.
 * Reuses {@link PrimeDropdownComponent} and treats JSON/env options as preferred targets:
 * if a configured option is missing or renamed in live master data, falls back cleanly
 * to the first valid live option and returns the actual selected label.
 */
public final class OpFlowUiFallbacks {

    private static final Logger LOG = LogManager.getLogger(OpFlowUiFallbacks.class);

    private OpFlowUiFallbacks() {
    }

    public static String selectDropdownWithFallback(Page page, Locator dropdown, String preferredText, String fieldName) {
        PrimeDropdownComponent prime = new PrimeDropdownComponent(page);
        if (preferredText != null && !preferredText.trim().isEmpty()) {
            try {
                if (prime.trySelectByTriggerAndOption(dropdown, preferredText.trim(), 2_500)) {
                    return preferredText.trim();
                }
            } catch (Exception ignored) {
            }
        }

        dropdown.scrollIntoViewIfNeeded();
        dropdown.click();
        page.waitForTimeout(350);

        Locator items = page.locator(".p-dropdown-panel:visible .p-dropdown-item, [role='listbox']:visible [role='option'], .p-dropdown-item:visible");
        try {
            items.first().waitFor(new Locator.WaitForOptions().setTimeout(4_000));
        } catch (Exception ignored) {
        }

        if (preferredText != null && !preferredText.trim().isEmpty()) {
            String sanitized = preferredText.trim().replaceAll("[^a-zA-Z0-9 &._-]", "");
            if (!sanitized.isEmpty()) {
                Locator exact = items.filter(new Locator.FilterOptions()
                        .setHasText(Pattern.compile("^\\s*" + Pattern.quote(sanitized).replace("\\Q", "").replace("\\E", "") + "\\s*$", Pattern.CASE_INSENSITIVE)))
                        .first();
                if (exact.count() > 0 && exact.isVisible()) {
                    String chosen = exact.innerText().trim();
                    exact.scrollIntoViewIfNeeded();
                    exact.click();
                    return chosen;
                }
                Locator partial = items.filter(new Locator.FilterOptions()
                        .setHasText(Pattern.compile(sanitized, Pattern.CASE_INSENSITIVE)))
                        .first();
                if (partial.count() > 0 && partial.isVisible()) {
                    String chosen = partial.innerText().trim();
                    partial.scrollIntoViewIfNeeded();
                    partial.click();
                    return chosen;
                }
            }
        }

        int count = items.count();
        for (int i = 0; i < count; i++) {
            Locator candidate = items.nth(i);
            if (candidate.isVisible()) {
                String txt = candidate.innerText().replaceAll("\\s+", " ").trim();
                if (!txt.isEmpty() && !txt.toLowerCase().startsWith("select ")) {
                    LOG.info("Preferred {} '{}' not found; falling back to live option '{}'", fieldName, preferredText, txt);
                    candidate.click();
                    return txt;
                }
            }
        }
        throw new IllegalStateException("No selectable option found for dropdown '" + fieldName + "'");
    }

    public static String selectVisibleOptionWithFallback(Page page, String preferredText, String fieldName) {
        if (preferredText != null && !preferredText.trim().isEmpty()) {
            String target = preferredText.trim();
            Locator exact = page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(target).setExact(true)).first();
            try {
                exact.waitFor(new Locator.WaitForOptions().setTimeout(2_000));
                exact.click();
                return target;
            } catch (Exception ignored) {
            }
            Locator partial = page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(target)).first();
            if (partial.count() > 0 && partial.isVisible()) {
                String chosen = partial.innerText().trim();
                partial.click();
                return chosen;
            }
        }

        Locator visibleOptions = page.locator("[role='option']:visible, .p-dropdown-item:visible");
        visibleOptions.first().waitFor(new Locator.WaitForOptions().setTimeout(4_000));
        int count = visibleOptions.count();
        for (int i = 0; i < count; i++) {
            Locator opt = visibleOptions.nth(i);
            if (opt.isVisible()) {
                String txt = opt.innerText().replaceAll("\\s+", " ").trim();
                if (!txt.isEmpty() && !txt.toLowerCase().startsWith("select ")) {
                    LOG.info("Preferred {} '{}' not found; falling back to live option '{}'", fieldName, preferredText, txt);
                    opt.click();
                    return txt;
                }
            }
        }
        throw new IllegalStateException("No visible option found for '" + fieldName + "'");
    }

    public static String selectAutocompleteWithFallback(Page page, String preferredText, String fieldName) {
        Locator options = page.locator(".p-autocomplete-item:visible, .p-autocomplete-panel li[role='option']:visible");
        try {
            options.first().waitFor(new Locator.WaitForOptions().setTimeout(6_000));
        } catch (Exception e) {
            return "";
        }

        if (preferredText != null && !preferredText.trim().isEmpty()) {
            String safeRegex = preferredText.trim().replaceAll("[^a-zA-Z0-9 ._-]", "").replaceAll("\\s+", "\\\\s+");
            if (!safeRegex.isEmpty()) {
                Locator matched = options.filter(new Locator.FilterOptions()
                        .setHasText(Pattern.compile(safeRegex, Pattern.CASE_INSENSITIVE)))
                        .first();
                if (matched.count() > 0 && matched.isVisible()) {
                    String txt = matched.innerText().replaceAll("\\s+", " ").trim();
                    matched.click();
                    return txt;
                }
            }
        }

        int count = options.count();
        for (int i = 0; i < count; i++) {
            Locator opt = options.nth(i);
            if (opt.isVisible()) {
                String txt = opt.innerText().replaceAll("\\s+", " ").trim();
                String low = txt.toLowerCase();
                if (!txt.isEmpty() && !low.contains("no records") && !low.contains("no results") && !low.contains("no physicians")) {
                    LOG.info("Preferred {} '{}' unavailable; falling back to live suggestion '{}'", fieldName, preferredText, txt);
                    opt.click();
                    return txt;
                }
            }
        }
        return "";
    }

    public static Response clickAndWaitForApi(Page page, Locator trigger, String urlFragment, int timeoutMs) {
        try {
            return page.waitForResponse(
                    res -> res.url() != null && res.url().contains(urlFragment) && res.status() >= 200 && res.status() < 400,
                    new Page.WaitForResponseOptions().setTimeout(timeoutMs),
                    () -> trigger.click()
            );
        } catch (Exception ignored) {
            return null;
        }
    }
}
