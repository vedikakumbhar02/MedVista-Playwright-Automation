package com.op_flow_lab_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.LabOrdersDataset;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;

/**
 * Automates Doctor Outpatient Consultation Lab Order placement (#PLAN_LO ->
 * Order Basket -> Mark To Bill).
 */
public class LabConsultationOrdersPage {

    public String createAndSubmitLabOrder(Page page, String uhid, LabOrdersDataset dataset, OpFlowContext OpFlowContext) {
        LabOrdersDataset cfg = dataset != null ? dataset : OpFlowDatasets.getActiveDataset().labOrders();
        AuthHelper.openModuleFromHome(page, "Outpatient Consultation");
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Doctor Consultation Queue")).click();

        Locator patientRow = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(uhid)))
                .first();
        Locator refreshBtn = page.locator("button:has(.pi-refresh), button[aria-label*='Refresh' i]").first();
        Locator clearSearchBtn = page.locator("header .pi-times, .layout-topbar .pi-times, button:has(.pi-times)")
                .first();
        long deadline = System.currentTimeMillis() + 60_000;
        while (!patientRow.isVisible()) {
            if (System.currentTimeMillis() >= deadline) {
                patientRow.waitFor();
                break;
            }
            try {
                patientRow.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
            } catch (TimeoutError ignored) {
                if (clearSearchBtn.count() > 0 && clearSearchBtn.isVisible()) {
                    clearSearchBtn.click();
                    page.waitForTimeout(500);
                }
                if (refreshBtn.count() > 0 && refreshBtn.isVisible()) {
                    refreshBtn.click();
                }
                page.waitForTimeout(1_000);
            }
        }

        page.mouse().move(800, 300);
        page.waitForTimeout(600);

        Locator startBtn = patientRow.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName(Pattern.compile("Start|Continue", Pattern.CASE_INSENSITIVE)))
                .first();
        if (startBtn.count() > 0 && startBtn.isVisible()) {
            startBtn.click();
        } else {
            patientRow.click();
        }

        Locator startConsultBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Start-Consult"));
        Locator planLo = page.locator("#PLAN_LO");
        startConsultBtn.or(planLo).first().waitFor();
        if (startConsultBtn.isVisible()) {
            startConsultBtn.click();
        }
        planLo.waitFor();
        planLo.click();

        Locator labDialog = page.locator(".p-dialog, [role='dialog']")
                .filter(new Locator.FilterOptions().setHasText("Lab Orders"))
                .first();
        labDialog.waitFor();

        Locator searchBox = labDialog.locator("#search, input[placeholder*='Search Lab Orders' i]").first();
        searchBox.waitFor();
        Locator hospitalTopRadio = labDialog.getByRole(AriaRole.RADIO,
                new Locator.GetByRoleOptions().setName("Hospital Top"));
        if (hospitalTopRadio.count() > 0 && hospitalTopRadio.isVisible()) {
            hospitalTopRadio.click();
            page.waitForTimeout(1_200);
        }

        String selectedLabTest = null;
        if (cfg.preferredTest() != null && !cfg.preferredTest().isBlank()) {
            searchBox.click();
            searchBox.fill(cfg.preferredTest().trim());
            page.waitForTimeout(800);
            Locator rows = labDialog.locator("tr.p-selectable-row");
            try {
                rows.first().waitFor(new Locator.WaitForOptions().setTimeout(4_000));
                selectedLabTest = pickRandomValidLabRow(page, rows, cfg, false);
            } catch (TimeoutError ignored) {
            }
        }
        List<String> shuffledQueries = new ArrayList<>(cfg.testQueries());
        Collections.shuffle(shuffledQueries);
        // Try non-CBC queries first so runs vary across LFT, TSH, RFT, ESR, etc.; keep
        // CBC only as last fallback
        shuffledQueries.sort((a, b) -> {
            boolean aCbc = "CBC".equalsIgnoreCase(a.trim());
            boolean bCbc = "CBC".equalsIgnoreCase(b.trim());
            return Boolean.compare(aCbc, bCbc);
        });
        for (String query : shuffledQueries) {
            if (selectedLabTest != null) {
                break;
            }
            searchBox.click();
            searchBox.fill(query);
            page.waitForTimeout(800);
            Locator rows = labDialog.locator("tr.p-selectable-row");
            try {
                rows.first().waitFor(new Locator.WaitForOptions().setTimeout(4_000));
            } catch (TimeoutError ignored) {
                continue;
            }
            selectedLabTest = pickRandomValidLabRow(page, rows, cfg, !"CBC".equalsIgnoreCase(query.trim()));
        }
        if (selectedLabTest == null) {
            searchBox.fill("");
            if (hospitalTopRadio.count() > 0 && hospitalTopRadio.isVisible()) {
                hospitalTopRadio.click();
            }
            Locator topRows = labDialog.locator("tr.p-selectable-row");
            topRows.first().waitFor(new Locator.WaitForOptions().setTimeout(8_000));
            selectedLabTest = pickRandomValidLabRow(page, topRows, cfg, true);
            if (selectedLabTest == null) {
                selectedLabTest = pickRandomValidLabRow(page, topRows, cfg, false);
            }
        }
        if (selectedLabTest == null) {
            throw new IllegalStateException(
                    "No available lab test found in Lab Orders for queries: " + cfg.testQueries());
        }

        labDialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("SaveExit")))
                .click();
        labDialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));

        Locator orderBasketBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(Pattern.compile("Order Basket", Pattern.CASE_INSENSITIVE))).first();
        Locator markToBillBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Mark To Bill"))
                .first();
        orderBasketBtn.or(markToBillBtn).first().waitFor();

        if (orderBasketBtn.count() > 0 && orderBasketBtn.isVisible()) {
            orderBasketBtn.click();
            Locator orderBasketDialog = page.locator(".p-dialog, [role='dialog']")
                    .filter(new Locator.FilterOptions().setHasText("Order Basket"))
                    .first();
            orderBasketDialog.waitFor();
            Locator dialogActionBtn = orderBasketDialog.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName(
                            Pattern.compile("Confirm|Submit|Place Order|Mark To Bill", Pattern.CASE_INSENSITIVE)))
                    .first();
            if (dialogActionBtn.count() > 0 && dialogActionBtn.isVisible()) {
                dialogActionBtn.scrollIntoViewIfNeeded();
                dialogActionBtn.click();
            } else {
                Locator closeBtn = orderBasketDialog.locator(".p-dialog-header-close, button[aria-label='Close']")
                        .first();
                if (closeBtn.count() > 0 && closeBtn.isVisible()) {
                    closeBtn.click();
                }
            }
            orderBasketDialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
        }

        if (markToBillBtn.count() > 0 && markToBillBtn.isVisible()) {
            markToBillBtn.click();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Continue"))).click();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes")).click();
            page.waitForTimeout(2_000);
        }

        if (OpFlowContext != null) {
            OpFlowContext.labOrderName = selectedLabTest;
            OpFlowContext.labOrdered = true;
        }
        System.out.println("      Submitted Lab Order: " + selectedLabTest + " for UHID: " + uhid);
        return selectedLabTest;
    }

    private String pickRandomValidLabRow(Page page, Locator rows, LabOrdersDataset cfg, boolean preferNonCbc) {
        int rowCount = rows.count();
        List<Integer> validIndices = new ArrayList<>();
        for (int i = 0; i < rowCount; i++) {
            Locator row = rows.nth(i);
            String cls = String.valueOf(row.getAttribute("class")).toLowerCase();
            String txt = row.innerText().replaceAll("\\s+", " ").trim();
            String upper = txt.toUpperCase();
            if (cls.contains("red") || txt.endsWith("N/A") || isExcludedLabRow(upper, cfg)) {
                continue;
            }
            if (preferNonCbc && upper.contains("UHLBHE014")) {
                continue;
            }
            validIndices.add(i);
        }
        if (validIndices.isEmpty()) {
            return null;
        }
        int pickIdx = validIndices.get(ThreadLocalRandom.current().nextInt(validIndices.size()));
        Locator chosen = rows.nth(pickIdx);
        String chosenText = chosen.innerText().replaceAll("\\s+", " ").trim();
        System.out.println("      Selected Lab Order (" + (pickIdx + 1) + "/" + rowCount + "): " + chosenText);
        chosen.click();
        page.waitForTimeout(800);
        return chosenText;
    }

    private boolean isExcludedLabRow(String upperRowText, LabOrdersDataset cfg) {
        for (String code : cfg.excludedTestCodes()) {
            if (code != null && !code.isBlank() && upperRowText.contains(code.trim().toUpperCase())) {
                return true;
            }
        }
        for (String kw : cfg.excludedKeywords()) {
            if (kw != null && !kw.isBlank() && upperRowText.contains(kw.trim().toUpperCase())) {
                return true;
            }
        }
        return false;
    }
}
