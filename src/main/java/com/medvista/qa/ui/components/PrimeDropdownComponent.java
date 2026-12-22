package com.medvista.qa.ui.components;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;

/**
 * Handles PrimeNG &lt;p-dropdown&gt; / [role="combobox"] controls and their portaled
 * .p-dropdown-panel overlays (including optional filter inputs).
 */
public class PrimeDropdownComponent {

    private final Page page;

    public PrimeDropdownComponent(Page page) {
        this.page = page;
    }

    public void selectByTriggerAndOption(Locator dropdownRoot, String optionText) {
        if (!trySelectByTriggerAndOption(dropdownRoot, optionText, 20_000)) {
            throw new IllegalStateException("Option '" + optionText + "' not found in dropdown.");
        }
    }

    public boolean trySelectByTriggerAndOption(Locator dropdownRoot, String optionText, double waitMs) {
        Locator trigger = dropdownRoot.locator(".p-dropdown, [role='combobox']").first();
        if (trigger.count() == 0) {
            trigger = dropdownRoot;
        }
        trigger.click();

        Locator panel = page.locator(".p-dropdown-panel:visible, [role='listbox']:visible").last();
        panel.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));

        Locator filterInput = panel.locator("input.p-dropdown-filter, input[role='searchbox']");
        if (filterInput.count() > 0 && filterInput.first().isVisible()) {
            filterInput.first().fill("");
            filterInput.first().fill(optionText);
        }

        Locator option = findOptionInPanel(panel, optionText);
        try {
            option.first().waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.VISIBLE)
                    .setTimeout(waitMs));
        } catch (Exception e) {
            if (filterInput.count() > 0 && filterInput.first().isVisible()) {
                filterInput.first().fill("");
            }
            page.keyboard().press("Escape");
            try {
                panel.waitFor(new Locator.WaitForOptions()
                        .setState(WaitForSelectorState.HIDDEN)
                        .setTimeout(2_000));
            } catch (Exception ignored) {
                // Panel may already be dismissed
            }
            return false;
        }
        option.first().click();
        panel.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
        return true;
    }

    private Locator findOptionInPanel(Locator panel, String optionText) {
        Locator exactRole = panel.getByRole(AriaRole.OPTION,
                new Locator.GetByRoleOptions().setName(optionText).setExact(true));
        if (exactRole.count() > 0) {
            return exactRole;
        }
        Locator partialRole = panel.getByRole(AriaRole.OPTION,
                new Locator.GetByRoleOptions().setName(optionText).setExact(false));
        if (partialRole.count() > 0) {
            return partialRole;
        }
        return panel.locator("li.p-dropdown-item, [role='option']").filter(
                new Locator.FilterOptions().setHasText(optionText));
    }

    public void selectByLabel(String labelText, String optionText) {
        selectByTriggerAndOption(findFieldContainer(labelText), optionText);
    }

    public boolean trySelectByLabel(String labelText, String optionText, double waitMs) {
        return trySelectByTriggerAndOption(findFieldContainer(labelText), optionText, waitMs);
    }

    public String getSelectedTextByLabel(String labelText) {
        Locator fieldContainer = findFieldContainer(labelText);
        return fieldContainer.locator(".p-dropdown-label, [role='combobox']").first().innerText().trim();
    }

    public boolean selectFirstOptionByLabel(String labelText) {
        return selectFirstOptionByTrigger(findFieldContainer(labelText));
    }

    public boolean selectFirstOptionByTrigger(Locator dropdownRoot) {
        Locator trigger = dropdownRoot.locator(".p-dropdown, [role='combobox']").first();
        if (trigger.count() == 0) {
            trigger = dropdownRoot;
        }
        trigger.click();
        Locator panel = page.locator(".p-dropdown-panel:visible, [role='listbox']:visible").last();
        panel.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        Locator filterInput = panel.locator("input.p-dropdown-filter, input[role='searchbox']");
        if (filterInput.count() > 0 && filterInput.first().isVisible()) {
            filterInput.first().fill("");
        }
        Locator options = panel.locator("li.p-dropdown-item, [role='option']");
        int count = options.count();
        if (count == 0) {
            dismissPanel(panel);
            return false;
        }
        Locator chosen = options.first();
        for (int i = 0; i < count; i++) {
            String txt = options.nth(i).innerText().trim();
            if (!txt.isEmpty() && !isPlaceholderOption(txt)) {
                chosen = options.nth(i);
                break;
            }
        }
        chosen.click();
        panel.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN));
        return true;
    }

    /**
     * Tries each preferred option in order (short timeout); if none exist in live master data,
     * dynamically selects the first valid option and returns the actually selected label text.
     */
    public String selectByLabelWithFallback(String labelText, String... preferredOptions) {
        Locator container = findFieldContainer(labelText);
        return selectByTriggerWithFallback(container, preferredOptions);
    }

    public String selectByTriggerWithFallback(Locator dropdownRoot, String... preferredOptions) {
        if (preferredOptions != null) {
            for (String candidate : preferredOptions) {
                if (candidate != null && !candidate.isBlank()
                        && trySelectByTriggerAndOption(dropdownRoot, candidate.trim(), 3_500)) {
                    return readTriggerText(dropdownRoot);
                }
            }
        }
        if (!selectFirstOptionByTrigger(dropdownRoot)) {
            throw new IllegalStateException("Dropdown has no selectable options available.");
        }
        return readTriggerText(dropdownRoot);
    }

    /**
     * Opens the dropdown for {@code labelText}, reads all live non-placeholder option texts,
     * and closes the panel.
     */
    public java.util.List<String> getOptionsByLabel(String labelText) {
        Locator container = findFieldContainer(labelText);
        Locator trigger = container.locator(".p-dropdown, [role='combobox']").first();
        if (trigger.count() == 0) {
            trigger = container;
        }
        trigger.click();
        Locator panel = page.locator(".p-dropdown-panel:visible, [role='listbox']:visible").last();
        panel.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        Locator filterInput = panel.locator("input.p-dropdown-filter, input[role='searchbox']");
        if (filterInput.count() > 0 && filterInput.first().isVisible()) {
            filterInput.first().fill("");
        }
        Locator options = panel.locator("li.p-dropdown-item, [role='option']");
        int count = options.count();
        java.util.List<String> texts = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) {
            String txt = options.nth(i).innerText().trim();
            if (!txt.isEmpty() && !isPlaceholderOption(txt)) {
                texts.add(txt);
            }
        }
        dismissPanel(panel);
        return texts;
    }

    private String readTriggerText(Locator dropdownRoot) {
        Locator label = dropdownRoot.locator(".p-dropdown-label, [role='combobox']").first();
        if (label.count() > 0) {
            return label.innerText().trim();
        }
        return dropdownRoot.innerText().trim();
    }

    private void dismissPanel(Locator panel) {
        page.keyboard().press("Escape");
        try {
            panel.waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.HIDDEN)
                    .setTimeout(2_000));
        } catch (Exception ignored) {
            // Panel may already be dismissed
        }
    }

    private static boolean isPlaceholderOption(String text) {
        String lower = text.trim().toLowerCase();
        return lower.isEmpty()
                || lower.equals("select")
                || lower.startsWith("select ")
                || lower.startsWith("--")
                || lower.equals("none");
    }

    private Locator findFieldContainer(String labelText) {
        // Avoid Java Pattern.quote (\Q...\E) because Playwright evaluates regexes in browser JS.
        String escaped = labelText.replaceAll("([\\\\.*+?^${}()|\\[\\]])", "\\\\$1");
        java.util.regex.Pattern exactLabel = java.util.regex.Pattern.compile(
                "^\\s*" + escaped + "\\s*\\*?\\s*:?\\s*$",
                java.util.regex.Pattern.CASE_INSENSITIVE);
        Locator labelMatch = page.locator("label:visible")
                .filter(new Locator.FilterOptions().setHasText(exactLabel));
        if (labelMatch.count() == 0) {
            labelMatch = page.locator("label:visible", new Page.LocatorOptions().setHasText(labelText));
        }
        Locator controlMatch = page.locator(".p-dropdown:visible, [role='combobox']:visible");
        return page.locator("div:visible")
                .filter(new Locator.FilterOptions().setHas(labelMatch))
                .filter(new Locator.FilterOptions().setHas(controlMatch))
                .last();
    }

    public void selectAutocomplete(Locator inputLocator, String searchText, String optionTextToClick) {
        if (!trySelectAutocomplete(inputLocator, searchText, optionTextToClick, 15_000)) {
            throw new IllegalStateException("Autocomplete option '" + optionTextToClick
                    + "' not found for query '" + searchText + "'.");
        }
    }

    /**
     * Tries the preferred autocomplete query/option first; if that physician/entity was renamed or removed
     * from master data, probes fallback queries and selects the first available live autocomplete option.
     *
     * @return the text of the option that was actually selected
     */
    public String selectAutocompleteWithFallback(Locator inputLocator, String preferredQuery,
                                                 String preferredOption, String... fallbackQueries) {
        if (preferredQuery != null && !preferredQuery.isBlank()
                && preferredOption != null && !preferredOption.isBlank()
                && trySelectAutocomplete(inputLocator, preferredQuery.trim(), preferredOption.trim(), 5_000)) {
            String val = inputLocator.inputValue().trim();
            return val.isEmpty() ? preferredOption.trim() : val;
        }
        java.util.LinkedHashSet<String> probes = new java.util.LinkedHashSet<>();
        if (preferredQuery != null && !preferredQuery.isBlank()) {
            probes.add(preferredQuery.trim());
        }
        if (fallbackQueries != null) {
            for (String fq : fallbackQueries) {
                if (fq != null && !fq.isBlank()) {
                    probes.add(fq.trim());
                }
            }
        }
        probes.addAll(java.util.List.of("Dr", "a", "e", "i", "s", "r", "m"));
        for (String probe : probes) {
            String picked = trySelectFirstAutocompleteOption(inputLocator, probe, 4_000);
            if (picked != null && !picked.isBlank()) {
                return picked;
            }
        }
        throw new IllegalStateException("No selectable autocomplete option found even after dynamic fallback probes.");
    }

    public boolean trySelectAutocomplete(Locator inputLocator, String searchText, String optionTextToClick, double waitMs) {
        inputLocator.click();
        inputLocator.fill("");
        // PrimeNG server-side autocomplete binds to keystrokes and debounce; avoid single-shot fill()
        inputLocator.pressSequentially(searchText, new Locator.PressSequentiallyOptions().setDelay(60));
        Locator overlay = page.locator(".p-autocomplete-panel:visible, [role='listbox']:visible").last();
        try {
            overlay.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(waitMs));
            Locator option = overlay.locator("li, [role='option']").filter(
                    new Locator.FilterOptions().setHasText(optionTextToClick)).first();
            option.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(waitMs));
            option.click();
            overlay.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN).setTimeout(5_000));
            return true;
        } catch (Exception e) {
            page.keyboard().press("Escape");
            return false;
        }
    }

    private String trySelectFirstAutocompleteOption(Locator inputLocator, String searchText, double waitMs) {
        inputLocator.click();
        inputLocator.fill("");
        inputLocator.pressSequentially(searchText, new Locator.PressSequentiallyOptions().setDelay(60));
        Locator overlay = page.locator(".p-autocomplete-panel:visible, [role='listbox']:visible").last();
        try {
            overlay.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(waitMs));
            Locator options = overlay.locator("li, [role='option']");
            options.first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(waitMs));
            int count = options.count();
            for (int i = 0; i < count; i++) {
                String txt = options.nth(i).innerText().trim();
                if (!txt.isEmpty() && !isPlaceholderOption(txt) && !txt.toLowerCase().contains("no results")) {
                    options.nth(i).click();
                    try {
                        overlay.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN).setTimeout(5_000));
                    } catch (Exception ignored) {
                        // Overlay may close immediately
                    }
                    return txt;
                }
            }
            page.keyboard().press("Escape");
            return null;
        } catch (Exception e) {
            page.keyboard().press("Escape");
            return null;
        }
    }
}
