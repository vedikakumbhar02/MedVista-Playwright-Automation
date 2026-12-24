package com.op_flow_medication_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.ConsultationDataset;
import com.medvista.qa.opflow.OpFlowUiFallbacks;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

public class ConsultationOrdersPage {

    public String createAndSubmitMedicationOrder(Page page, String uhid) {
        return createAndSubmitMedicationOrder(page, uhid, Set.of(), OpFlowDatasets.getActiveDataset().consultation());
    }

    public String createAndSubmitMedicationOrder(Page page, String uhid, Set<String> excludedMeds) {
        return createAndSubmitMedicationOrder(page, uhid, excludedMeds, OpFlowDatasets.getActiveDataset().consultation());
    }

    public String createAndSubmitMedicationOrder(Page page, String uhid, Set<String> excludedMeds, ConsultationDataset dataset) {
        AuthHelper.openModuleFromHome(page, "Outpatient Consultation");
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Doctor Consultation Queue")).click();

        // Select the exact registered patient by MRI / UHID number (clearing stale search filter & refreshing if needed)
        Locator patientRow = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(uhid))).first();
        Locator refreshBtn = page.locator("button:has(.pi-refresh), button[aria-label*='Refresh' i]").first();
        Locator clearSearchBtn = page.locator("header .pi-times, .layout-topbar .pi-times, button:has(.pi-times)").first();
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

        // Move mouse away from left hover-sidebar so it collapses and uncovers the Start button
        page.mouse().move(800, 300);
        page.waitForTimeout(600);

        Locator startBtn = patientRow.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("Start|Continue", Pattern.CASE_INSENSITIVE))).first();
        if (startBtn.count() > 0 && startBtn.isVisible()) {
            startBtn.click();
        } else {
            // If patient was already marked Ready to Bill, open action menu or row to re-enter consultation
            Locator actionMenuBtn = patientRow.getByRole(AriaRole.BUTTON).last();
            if (actionMenuBtn.count() > 0 && actionMenuBtn.isVisible()) {
                actionMenuBtn.click();
                Locator consultItem = page.getByRole(AriaRole.MENUITEM, new Page.GetByRoleOptions().setName(Pattern.compile("Consult|Casesheet|Order|Start|Continue", Pattern.CASE_INSENSITIVE))).first();
                if (consultItem.count() > 0 && consultItem.isVisible()) {
                    consultItem.click();
                } else {
                    patientRow.click();
                }
            } else {
                patientRow.click();
            }
        }

        Locator startConsultBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Start-Consult"));
        Locator planMo = page.locator("#PLAN_MO");
        startConsultBtn.or(planMo).first().waitFor();
        if (startConsultBtn.isVisible()) {
            startConsultBtn.click();
        }

        // Add Medication Orders (#PLAN_MO)
        planMo.click();
        Locator searchMedBox = page.getByRole(AriaRole.SEARCHBOX, new Page.GetByRoleOptions().setName("Search Medication"));
        searchMedBox.click();
        page.getByRole(AriaRole.RADIO, new Page.GetByRoleOptions().setName("Hospital Top")).click();

        Locator medCandidates = page.locator("tr, li, [role='option'], .p-card, .med-item")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("\\b(TAB|CAP|SYP|INJ|DROPS|CREAM|GEL|MG)\\b", Pattern.CASE_INSENSITIVE)));
        try {
            medCandidates.first().waitFor(new Locator.WaitForOptions().setTimeout(8_000));
        } catch (TimeoutError e) {
            List<String> fallbacks = dataset.medSearchFallbacks();
            String query = fallbacks.get(ThreadLocalRandom.current().nextInt(fallbacks.size()));
            System.out.println("      Hospital Top empty; searching medication with '" + query + "'...");
            searchMedBox.fill(query);
            medCandidates.first().waitFor();
        }

        int medCount = medCandidates.count();
        List<Integer> availableIndices = new ArrayList<>();
        for (int i = 0; i < medCount; i++) {
            String candidateText = medCandidates.nth(i).innerText().replaceAll("\\s+", " ").trim();
            if (!excludedMeds.contains(candidateText)) {
                availableIndices.add(i);
            }
        }
        int chosenMedIdx = availableIndices.isEmpty()
                ? ThreadLocalRandom.current().nextInt(medCount)
                : availableIndices.get(ThreadLocalRandom.current().nextInt(availableIndices.size()));
        Locator chosenMed = medCandidates.nth(chosenMedIdx);
        String selectedMed = chosenMed.innerText().replaceAll("\\s+", " ").trim();
        System.out.println("      Selected medication (" + (chosenMedIdx + 1) + "/" + medCount + "): " + selectedMed);
        chosenMed.click();

        page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName("Select Frequency")).click();
        OpFlowUiFallbacks.selectVisibleOptionWithFallback(page, dataset.frequency(), "Medication Frequency");
        page.waitForTimeout(300);
        OpFlowUiFallbacks.selectVisibleOptionWithFallback(page, dataset.priority(), "Medication Priority");

        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("SaveExit"))).click();

        // Confirm order through Order Basket (or Mark To Bill -> Continue -> Yes)
        Locator orderBasketBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Order Basket", Pattern.CASE_INSENSITIVE))).first();
        Locator markToBillBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Mark To Bill")).first();
        orderBasketBtn.or(markToBillBtn).first().waitFor();
        if (orderBasketBtn.count() > 0 && orderBasketBtn.isVisible()) {
            orderBasketBtn.click();
            Locator orderBasketDialog = page.locator(".p-dialog, [role='dialog']")
                    .filter(new Locator.FilterOptions().setHasText("Order Basket"))
                    .first();
            orderBasketDialog.waitFor();
            Locator dialogActionBtn = orderBasketDialog.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName(Pattern.compile("Confirm|Submit|Place Order|Mark To Bill", Pattern.CASE_INSENSITIVE))).first();
            if (dialogActionBtn.count() > 0) {
                dialogActionBtn.scrollIntoViewIfNeeded();
                dialogActionBtn.click();
            } else {
                Locator closeBtn = orderBasketDialog.locator(".p-dialog-header-close, button[aria-label='Close']").first();
                if (closeBtn.count() > 0 && closeBtn.isVisible()) {
                    closeBtn.click();
                }
            }
            page.waitForTimeout(800);
        }

        if (markToBillBtn.count() > 0 && markToBillBtn.isVisible()) {
            markToBillBtn.click();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Continue"))).click();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes")).click();
        }
        page.waitForTimeout(1_500);
        return selectedMed;
    }
}
