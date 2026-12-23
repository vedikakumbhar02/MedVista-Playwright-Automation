package com.op_flow_medication_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.PharmacyDataset;
import com.medvista.qa.opflow.OpFlowMasterDataResolver;
import com.medvista.qa.opflow.OpFlowUiFallbacks;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.util.regex.Pattern;

public class PharmacyPage {

    public enum ScreeningOutcome {
        DISPENSED,
        ALL_MEDS_RED,
        PATIENT_NOT_FOUND
    }

    public String openPharmacyAndStartShift(Page page, String pharmacyPassword) {
        return openPharmacyAndStartShift(page, pharmacyPassword, OpFlowDatasets.getActiveDataset().pharmacy());
    }

    public String openPharmacyAndStartShift(Page page, String pharmacyPassword, PharmacyDataset dataset) {
        String counterName = dataset.counter();
        String openingBalance = dataset.openingBalance();
        AuthHelper.openModuleFromHome(page, "Pharmacy");

        page.locator("a").filter(new Locator.FilterOptions().setHasText("Screening")).click();
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("All ePrescriptions")).click();

        Locator shiftLoginDialog = page.locator(".p-dialog, [role='dialog']")
                .filter(new Locator.FilterOptions().setHasText("Shift Login"))
                .first();
        Locator screeningHeader = page.locator("input[placeholder*='Search Patient Name' i], table th:has-text('ePrescription No'), table th:has-text('Encounter No')").first();
        try {
            shiftLoginDialog.waitFor(new Locator.WaitForOptions().setTimeout(2_500));
        } catch (com.microsoft.playwright.TimeoutError ignored) {
        }
        shiftLoginDialog.or(screeningHeader).first().waitFor();

        if (shiftLoginDialog.isVisible()) {
            String dialogText = shiftLoginDialog.innerText().toUpperCase();
            boolean isOpCounter = dialogText.contains(counterName.toUpperCase());

            // Log in on the modal (either to proceed with OP, or to dismiss modal overlay before Shift Management)
            page.locator("input[type=\"password\"]").fill(pharmacyPassword);
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Login")).click();
            shiftLoginDialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));

            if (isOpCounter) {
                System.out.println("      Active counter is already " + counterName + "; proceeding to dispense...");
                return counterName + " (Already Active)";
            }
            System.out.println("      Active counter is not " + counterName + "; ending active shift and starting " + counterName + " shift...");
        } else {
            System.out.println("      Screening screen is already active without Shift Login; checking Shift Schedule...");
        }

        page.locator("a").filter(new Locator.FilterOptions().setHasText("Shift Management")).click();
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Shift Schedule")).click();

        Locator activeShiftRow = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile("Active"))).first();
        Locator startShiftBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Start Shift"));
        activeShiftRow.or(startShiftBtn).first().waitFor();

        if (!activeShiftRow.isVisible()) {
            Locator filterCaret = page.locator("span.custom-button i.pi-caret-down").first();
            if (filterCaret.count() > 0 && filterCaret.isVisible()) {
                System.out.println("      No active shift listed under Today; checking Last 30 days in Shift Schedule...");
                filterCaret.click();
                Locator overlay = page.locator(".p-overlaypanel").first();
                overlay.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
                Locator last30 = overlay.locator(".list-item")
                        .filter(new Locator.FilterOptions().setHasText("Last 30 days"))
                        .first();
                if (last30.count() > 0 && last30.isVisible()) {
                    last30.click();
                }
                Locator searchFilterBtn = overlay.locator("button")
                        .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^Search$")))
                        .first();
                if (searchFilterBtn.count() > 0 && searchFilterBtn.isVisible()) {
                    searchFilterBtn.click();
                }
                try {
                    activeShiftRow.waitFor(new Locator.WaitForOptions().setTimeout(4_000));
                } catch (com.microsoft.playwright.TimeoutError ignored) {
                }
            }
        }

        if (activeShiftRow.isVisible()) {
            if (activeShiftRow.innerText().toUpperCase().contains(counterName.toUpperCase())) {
                System.out.println("      Active shift in Shift Schedule is already " + counterName + "; returning to Screening...");
                page.locator("a").filter(new Locator.FilterOptions().setHasText("Screening")).click();
                page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("All ePrescriptions")).click();
                return counterName + " (Verified Active)";
            }
            // Click "Shift" button in the Action column of the active IP shift row
            Locator shiftActionBtn = activeShiftRow.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName(Pattern.compile("Shift", Pattern.CASE_INSENSITIVE))).first();
            shiftActionBtn.click();
            page.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName("End Shift")).locator("a").click();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("End").setExact(true)).click();
            page.waitForTimeout(1_000);
            for (int i = 0; i < 2; i++) {
                Locator closeBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Close")).first();
                if (closeBtn.count() > 0 && closeBtn.isVisible()) {
                    closeBtn.click();
                    page.waitForTimeout(500);
                }
            }
        }

        startShiftBtn.waitFor();
        startShiftBtn.click();

        Locator startShiftDialog = page.locator(".p-dialog")
                .filter(new Locator.FilterOptions().setHasText("Start Shift"))
                .first();
        startShiftDialog.waitFor();

        String resolvedCounter = OpFlowUiFallbacks.selectDropdownWithFallback(
                page, startShiftDialog.locator("p-dropdown").first(), counterName, "Pharmacy Counter");
        startShiftDialog.locator("input[role='spinbutton']").first().fill(openingBalance);
        startShiftDialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Start").setExact(true)).click();
        startShiftDialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));

        page.locator("a").filter(new Locator.FilterOptions().setHasText("Screening")).click();
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("All ePrescriptions")).click();
        try {
            shiftLoginDialog.waitFor(new Locator.WaitForOptions().setTimeout(2_500));
        } catch (com.microsoft.playwright.TimeoutError ignored) {
        }
        shiftLoginDialog.or(screeningHeader).first().waitFor();
        if (shiftLoginDialog.isVisible()) {
            page.locator("input[type=\"password\"]").fill(pharmacyPassword);
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Login")).click();
            shiftLoginDialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
        }
        return resolvedCounter + " (Started, Opening Balance: " + openingBalance + ")";
    }

    public boolean dispenseAndBillPrescription(Page page, String uhid) {
        return dispenseAndBillPrescription(page, uhid, null);
    }

    public boolean dispenseAndBillPrescription(Page page, String uhid, OpFlowContext OpFlowContext) {
        return dispenseAndBillPrescriptionWithOutcome(page, uhid, OpFlowContext) == ScreeningOutcome.DISPENSED;
    }

    public ScreeningOutcome dispenseAndBillPrescriptionWithOutcome(Page page, String uhid, OpFlowContext OpFlowContext) {
        System.out.println("      Waiting for UHID " + uhid + " to appear on Pharmacy Screening screen...");
        Locator patientRow = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(uhid))).first();
        Locator refreshBtn = page.locator("button:has(.pi-refresh), button[aria-label*='Refresh' i]").first();
        Locator searchBox = page.locator("input[placeholder*='Search Patient Name' i]").first();
        String patientSearchName = (OpFlowContext != null && OpFlowContext.patientFirstName != null && !OpFlowContext.patientFirstName.isBlank())
                ? OpFlowContext.patientFirstName
                : "";
        String patientFullName = (OpFlowContext != null && OpFlowContext.patientFullName != null && !OpFlowContext.patientFullName.isBlank())
                ? OpFlowContext.patientFullName
                : "";

        try {
            patientRow.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
        } catch (com.microsoft.playwright.TimeoutError ignored) {
        }

        if (!patientRow.isVisible() && !patientSearchName.isEmpty() && searchBox.count() > 0 && searchBox.isVisible()) {
            System.out.println("      Not visible initially; searching Pharmacy Screening by patient name: " + patientSearchName);
            searchBox.fill(patientSearchName);
            searchBox.press("Enter");
            try {
                patientRow.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
            } catch (com.microsoft.playwright.TimeoutError ignored) {
            }
        }

        if (!patientRow.isVisible() && !patientFullName.isEmpty() && !patientFullName.equals(patientSearchName)
                && searchBox.count() > 0 && searchBox.isVisible()) {
            System.out.println("      Retrying Pharmacy Screening search by full name: " + patientFullName);
            searchBox.fill(patientFullName);
            searchBox.press("Enter");
            try {
                patientRow.waitFor(new Locator.WaitForOptions().setTimeout(6_000));
            } catch (com.microsoft.playwright.TimeoutError ignored) {
            }
        }

        if (!patientRow.isVisible() && refreshBtn.count() > 0 && refreshBtn.isVisible()) {
            refreshBtn.click();
            try {
                patientRow.waitFor(new Locator.WaitForOptions().setTimeout(5_000));
            } catch (com.microsoft.playwright.TimeoutError ignored) {
            }
        }

        if (!patientRow.isVisible()) {
            System.out.println("      Patient UHID " + uhid + " not found on Pharmacy Screening; skipping Pharmacy and proceeding to FDM Appointment List Billing...");
            AuthHelper.closePopupTabs(page);
            AuthHelper.dismissModalOverlay(page);
            Locator homeLink = page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("MedVista")).first();
            if (homeLink.count() > 0 && homeLink.isVisible()) {
                homeLink.click();
                page.waitForTimeout(1_000);
            }
            return ScreeningOutcome.PATIENT_NOT_FOUND;
        }

        patientRow.scrollIntoViewIfNeeded();
        Locator actionBtn = patientRow.getByRole(AriaRole.BUTTON).first();
        actionBtn.waitFor();
        System.out.println("      Found exact patient UHID " + uhid + " on Screening; starting pharmacy workflow...");
        actionBtn.click();
        page.waitForTimeout(2_000);

        // Check if ordered medication rows are highlighted in red (unavailable / out of stock)
        Locator screeningSelectAll = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName("All items unselected Item")).locator("div").nth(2);
        screeningSelectAll.waitFor();
        @SuppressWarnings("unchecked")
        java.util.List<Integer> validRowIndices = (java.util.List<Integer>) page.evaluate("() => {" +
                "const rows = Array.from(document.querySelectorAll('table tbody tr'));" +
                "const valid = [];" +
                "rows.forEach((tr, idx) => {" +
                "  const text = (tr.innerText || '').trim();" +
                "  if (!text) return;" +
                "  const els = [tr, ...tr.querySelectorAll('td, span, div, a')];" +
                "  const isRed = els.some(el => {" +
                "    const cls = (el.className || '').toString().toLowerCase();" +
                "    if (cls.includes('red') || cls.includes('danger')) return true;" +
                "    const c = getComputedStyle(el).color;" +
                "    const m = c && c.match(/rgb\\((\\d+),\\s*(\\d+),\\s*(\\d+)\\)/);" +
                "    return m && Number(m[1]) > 180 && Number(m[2]) < 90 && Number(m[3]) < 90;" +
                "  });" +
                "  if (!isRed) valid.push(idx);" +
                "});" +
                "return valid;" +
                "}");
        if (validRowIndices == null || validRowIndices.isEmpty()) {
            System.out.println("      Ordered medication is showing in RED (unavailable); returning to Doctor to place another medication order...");
            return ScreeningOutcome.ALL_MEDS_RED;
        }

        // Screening: if all rows are valid use select-all, otherwise select only non-red rows
        int totalBodyRows = page.locator("table tbody tr").count();
        if (validRowIndices.size() == totalBodyRows) {
            screeningSelectAll.click();
        } else {
            System.out.println("      Skipping red medication row(s); selecting " + validRowIndices.size() + " available medication(s)...");
            for (int idx : validRowIndices) {
                page.locator("table tbody tr").nth(idx).locator("p-checkbox, [role='checkbox'], input[type='checkbox'], .p-checkbox-box").first().click();
            }
        }
        page.waitForTimeout(2_000);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Complete Screening"))).click();
        page.waitForTimeout(2_000);

        // Pick & Pack: select all medication checkboxes first, then Complete Pick & Pack
        Locator pickPackSelectAll = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName("All items unselected Item")).locator("div").nth(2);
        pickPackSelectAll.waitFor();
        pickPackSelectAll.click();
        page.waitForTimeout(2_000);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Complete Pick & Pack"))).click();
        page.waitForTimeout(2_000);

        // Verification: select checkbox if present, then Complete Verification
        Locator verifySelectAll = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName("All items unselected Item")).locator("div").nth(2);
        if (verifySelectAll.count() > 0 && verifySelectAll.isVisible()) {
            verifySelectAll.click();
            page.waitForTimeout(2_000);
        }
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Complete Verification"))).click();
        page.waitForTimeout(2_000);
        Locator confirmVerifyBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Complete Verification").setExact(true));
        if (confirmVerifyBtn.count() > 0 && confirmVerifyBtn.isVisible()) {
            confirmVerifyBtn.click();
            page.waitForTimeout(2_000);
        }

        // Billing
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Proceed To Billing")).click();
        page.waitForTimeout(2_000);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Commit & Print")).click();
        page.waitForTimeout(2_000);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes")).click();
        page.waitForTimeout(2_000);

        AuthHelper.closePopupTabs(page);
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("MedVista")).click();
        AuthHelper.closePopupTabs(page);
        AuthHelper.dismissModalOverlay(page);
        return ScreeningOutcome.DISPENSED;
    }
}
