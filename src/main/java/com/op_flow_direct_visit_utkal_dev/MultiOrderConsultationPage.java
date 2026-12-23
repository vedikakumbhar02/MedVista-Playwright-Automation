package com.op_flow_direct_visit_utkal_dev;

import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets.ConsultationDataset;
import com.medvista.qa.opflow.OpFlowDatasets.LabOrdersDataset;
import com.medvista.qa.opflow.OpFlowDatasets.OpFlowDataset;
import com.medvista.qa.opflow.OpFlowDatasets.RadiologyOrdersDataset;
import com.medvista.qa.opflow.OpFlowUiFallbacks;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;

/**
 * Places Lab (#PLAN_LO), Medication (#PLAN_MO), and Radiology (#PLAN_RO) orders
 * inside a single Doctor consultation session before submitting Order Basket ->
 * Mark To Bill.
 */
public class MultiOrderConsultationPage {

    public static final class MultiOrderResult {
        private final String labOrder;
        private final String medicationOrder;
        private final String radiologyOrder;

        public MultiOrderResult(String labOrder, String medicationOrder, String radiologyOrder) {
            this.labOrder = labOrder;
            this.medicationOrder = medicationOrder;
            this.radiologyOrder = radiologyOrder;
        }

        public String labOrder() {
            return labOrder;
        }

        public String medicationOrder() {
            return medicationOrder;
        }

        public String radiologyOrder() {
            return radiologyOrder;
        }
    }

    public MultiOrderResult placeAllConsultationOrders(
            Page page,
            String uhid,
            OpFlowDataset dataset,
            Set<String> excludedMeds,
            OpFlowContext flowContext) {
        AuthHelper.openModuleFromHome(page, "Outpatient Consultation");
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Doctor Consultation Queue")).click();

        Locator patientRow = waitForPatientRow(page, uhid);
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
        startConsultBtn.or(planLo).first().waitFor(new Locator.WaitForOptions().setTimeout(25_000));
        if (startConsultBtn.isVisible()) {
            startConsultBtn.click();
        }
        planLo.waitFor();

        // 1. Add Lab Order (#PLAN_LO)
        String labOrder = addLabOrder(page, dataset.labOrders());
        if (flowContext != null) {
            flowContext.labOrderName = labOrder;
            flowContext.labOrdered = true;
        }

        // 2. Add Medication Order (#PLAN_MO)
        String medOrder = addMedicationOrder(page, dataset.consultation(), excludedMeds);
        if (flowContext != null) {
            flowContext.selectedMedication = medOrder;
            flowContext.medicationOrdered = true;
        }

        // 3. Add Radiology Order (#PLAN_RO)
        String radOrder = addRadiologyOrder(page, dataset.radiologyOrders());
        if (flowContext != null) {
            flowContext.radiologyOrderName = radOrder;
            flowContext.radiologyOrdered = true;
        }

        // 4. Submit all orders via Order Basket -> Mark To Bill -> Continue -> Yes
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

        System.out.println("      Submitted Combined Orders for UHID " + uhid
                + " | Lab: " + labOrder + " | Med: " + medOrder + " | Rad: " + radOrder);
        return new MultiOrderResult(labOrder, medOrder, radOrder);
    }

    private Locator waitForPatientRow(Page page, String uhid) {
        Locator readyRow = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(uhid)))
                .filter(new Locator.FilterOptions().setHas(
                        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions()
                                .setName(Pattern.compile("Start|Continue", Pattern.CASE_INSENSITIVE)))))
                .first();
        Locator anyRow = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(uhid)))
                .first();
        Locator refreshBtn = page.locator("button:has(.pi-refresh), button[aria-label*='Refresh' i]").first();
        Locator clearSearchBtn = page.locator("header .pi-times, .layout-topbar .pi-times, button:has(.pi-times)")
                .first();
        long deadline = System.currentTimeMillis() + 60_000;
        while (!readyRow.isVisible()) {
            if (System.currentTimeMillis() >= deadline) {
                anyRow.waitFor();
                break;
            }
            try {
                readyRow.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
            } catch (TimeoutError ignored) {
                if (anyRow.isVisible() && anyRow.getByRole(AriaRole.BUTTON,
                        new Locator.GetByRoleOptions().setName(Pattern.compile("Start|Continue", Pattern.CASE_INSENSITIVE))).count() > 0) {
                    return anyRow;
                }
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
        return readyRow.isVisible() ? readyRow : anyRow;
    }

    private String addLabOrder(Page page, LabOrdersDataset cfg) {
        page.locator("#PLAN_LO").click();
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
            page.waitForTimeout(1_000);
        }

        String selected = null;
        if (cfg.preferredTest() != null && !cfg.preferredTest().isBlank()) {
            selected = trySearchOrderDialogRow(page, labDialog, searchBox, cfg.preferredTest().trim(),
                    cfg.excludedTestCodes(), cfg.excludedKeywords(), false);
        }
        List<String> shuffled = new ArrayList<>(cfg.testQueries());
        Collections.shuffle(shuffled);
        shuffled.sort((a, b) -> Boolean.compare("CBC".equalsIgnoreCase(a.trim()), "CBC".equalsIgnoreCase(b.trim())));
        for (String q : shuffled) {
            if (selected != null)
                break;
            selected = trySearchOrderDialogRow(page, labDialog, searchBox, q,
                    cfg.excludedTestCodes(), cfg.excludedKeywords(), !"CBC".equalsIgnoreCase(q.trim()));
        }
        if (selected == null) {
            searchBox.fill("");
            if (hospitalTopRadio.count() > 0 && hospitalTopRadio.isVisible()) {
                hospitalTopRadio.click();
                page.waitForTimeout(800);
            }
            selected = pickValidOrderRow(page, labDialog.locator("tr.p-selectable-row"),
                    cfg.excludedTestCodes(), cfg.excludedKeywords(), false);
        }
        if (selected == null) {
            throw new IllegalStateException("No available Lab order found in #PLAN_LO");
        }
        labDialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("SaveExit")))
                .click();
        labDialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
        page.waitForTimeout(600);
        return selected;
    }

    private String addMedicationOrder(Page page, ConsultationDataset cfg, Set<String> excludedMeds) {
        page.locator("#PLAN_MO").click();
        Locator searchMedBox = page.getByRole(AriaRole.SEARCHBOX,
                new Page.GetByRoleOptions().setName("Search Medication"));
        searchMedBox.waitFor();
        searchMedBox.click();
        page.getByRole(AriaRole.RADIO, new Page.GetByRoleOptions().setName("Hospital Top")).click();

        Locator medCandidates = page.locator("tr, li, [role='option'], .p-card, .med-item")
                .filter(new Locator.FilterOptions().setHasText(
                        Pattern.compile("\\b(TAB|CAP|SYP|INJ|DROPS|CREAM|GEL|MG)\\b", Pattern.CASE_INSENSITIVE)));
        try {
            medCandidates.first().waitFor(new Locator.WaitForOptions().setTimeout(8_000));
        } catch (TimeoutError e) {
            List<String> fallbacks = cfg.medSearchFallbacks();
            String query = fallbacks.get(ThreadLocalRandom.current().nextInt(fallbacks.size()));
            searchMedBox.fill(query);
            medCandidates.first().waitFor();
        }

        int medCount = medCandidates.count();
        List<Integer> available = new ArrayList<>();
        for (int i = 0; i < medCount; i++) {
            String t = medCandidates.nth(i).innerText().replaceAll("\\s+", " ").trim();
            if (excludedMeds == null || !excludedMeds.contains(t)) {
                available.add(i);
            }
        }
        int idx = available.isEmpty()
                ? ThreadLocalRandom.current().nextInt(medCount)
                : available.get(ThreadLocalRandom.current().nextInt(available.size()));
        Locator chosen = medCandidates.nth(idx);
        String selectedMed = chosen.innerText().replaceAll("\\s+", " ").trim();
        System.out.println("      Selected Medication (" + (idx + 1) + "/" + medCount + "): " + selectedMed);
        chosen.click();

        page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName("Select Frequency")).click();
        OpFlowUiFallbacks.selectVisibleOptionWithFallback(page, cfg.frequency(), "Medication Frequency");
        page.waitForTimeout(300);
        OpFlowUiFallbacks.selectVisibleOptionWithFallback(page, cfg.priority(), "Medication Priority");

        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("SaveExit"))).click();
        searchMedBox.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
        page.waitForTimeout(600);
        return selectedMed;
    }

    private String addRadiologyOrder(Page page, RadiologyOrdersDataset cfg) {
        page.locator("#PLAN_RO").click();
        Locator radDialog = page.locator(".p-dialog, [role='dialog']")
                .filter(new Locator.FilterOptions().setHasText("Radiology Orders"))
                .first();
        radDialog.waitFor();

        Locator searchBox = radDialog.locator("#search, input[placeholder*='Search Radiology Orders' i]").first();
        searchBox.waitFor();
        Locator hospitalTopRadio = radDialog.getByRole(AriaRole.RADIO,
                new Locator.GetByRoleOptions().setName("Hospital Top"));
        if (hospitalTopRadio.count() > 0 && hospitalTopRadio.isVisible()) {
            hospitalTopRadio.click();
            page.waitForTimeout(1_000);
        }

        String selected = null;
        if (cfg.preferredTest() != null && !cfg.preferredTest().isBlank()) {
            selected = trySearchOrderDialogRow(page, radDialog, searchBox, cfg.preferredTest().trim(),
                    cfg.excludedTestCodes(), cfg.excludedKeywords(), false);
        }
        List<String> shuffled = new ArrayList<>(cfg.testQueries());
        Collections.shuffle(shuffled);
        for (String q : shuffled) {
            if (selected != null)
                break;
            selected = trySearchOrderDialogRow(page, radDialog, searchBox, q,
                    cfg.excludedTestCodes(), cfg.excludedKeywords(), false);
        }
        if (selected == null) {
            searchBox.fill("");
            if (hospitalTopRadio.count() > 0 && hospitalTopRadio.isVisible()) {
                hospitalTopRadio.click();
                page.waitForTimeout(800);
            }
            selected = pickValidOrderRow(page, radDialog.locator("tr.p-selectable-row"),
                    cfg.excludedTestCodes(), cfg.excludedKeywords(), false);
        }
        if (selected == null) {
            throw new IllegalStateException("No available Radiology order found in #PLAN_RO");
        }
        radDialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("SaveExit")))
                .click();
        radDialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
        page.waitForTimeout(600);
        return selected;
    }

    private String trySearchOrderDialogRow(
            Page page,
            Locator dialog,
            Locator searchBox,
            String query,
            List<String> excludedCodes,
            List<String> excludedKeywords,
            boolean skipCbc) {
        searchBox.click();
        searchBox.fill(query);
        page.waitForTimeout(800);
        Locator rows = dialog.locator("tr.p-selectable-row");
        try {
            rows.first().waitFor(new Locator.WaitForOptions().setTimeout(4_000));
        } catch (TimeoutError ignored) {
            return null;
        }
        return pickValidOrderRow(page, rows, excludedCodes, excludedKeywords, skipCbc);
    }

    private String pickValidOrderRow(
            Page page,
            Locator rows,
            List<String> excludedCodes,
            List<String> excludedKeywords,
            boolean skipCbc) {
        int count = rows.count();
        List<Integer> valid = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Locator r = rows.nth(i);
            String cls = String.valueOf(r.getAttribute("class")).toLowerCase();
            String txt = r.innerText().replaceAll("\\s+", " ").trim();
            String upper = txt.toUpperCase();
            if (cls.contains("red") || txt.endsWith("N/A") || isExcluded(upper, excludedCodes, excludedKeywords)) {
                continue;
            }
            if (skipCbc && upper.contains("UHLBHE014")) {
                continue;
            }
            valid.add(i);
        }
        if (valid.isEmpty()) {
            return null;
        }
        int pick = valid.get(ThreadLocalRandom.current().nextInt(valid.size()));
        Locator chosen = rows.nth(pick);
        String chosenText = chosen.innerText().replaceAll("\\s+", " ").trim();
        System.out.println("      Selected Order (" + (pick + 1) + "/" + count + "): " + chosenText);
        chosen.click();
        page.waitForTimeout(700);
        return chosenText;
    }

    private boolean isExcluded(String upper, List<String> codes, List<String> kws) {
        for (String c : codes) {
            if (c != null && !c.isBlank() && upper.contains(c.trim().toUpperCase()))
                return true;
        }
        for (String k : kws) {
            if (k != null && !k.isBlank() && upper.contains(k.trim().toUpperCase()))
                return true;
        }
        return false;
    }
}
