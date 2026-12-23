package com.op_flow_medication_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.FdmBillingDataset;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

public class FdmBillingPage {

    public void finalizeAppointmentBill(Page page, String uhid) {
        finalizeAppointmentBill(page, uhid, OpFlowDatasets.getActiveDataset().fdmBilling());
    }

    public void finalizeAppointmentBill(Page page, String uhid, FdmBillingDataset dataset) {
        Locator appointmentMenu = page.locator("a").filter(new Locator.FilterOptions().setHasText(Pattern.compile("^Appointment$"))).first();
        if (!appointmentMenu.isVisible()) {
            AuthHelper.openModuleFromHome(page, "Front Desk Management");
        }
        appointmentMenu.waitFor();
        appointmentMenu.click();
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Appointment List")).click();

        // Move mouse away from left hover-sidebar so it collapses and uncovers the table
        page.mouse().move(800, 300);
        page.waitForTimeout(2_000);

        Locator patientAppt = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(uhid))).first();
        Locator refreshBtn = page.locator("button:has(.pi-refresh), button[aria-label*='Refresh' i]").first();
        long deadline = System.currentTimeMillis() + 60_000;
        while (!patientAppt.isVisible()) {
            if (System.currentTimeMillis() >= deadline) {
                patientAppt.waitFor();
                break;
            }
            try {
                patientAppt.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
            } catch (TimeoutError ignored) {
                if (refreshBtn.count() > 0 && refreshBtn.isVisible()) {
                    refreshBtn.click();
                }
                page.waitForTimeout(2_000);
            }
        }
        patientAppt.scrollIntoViewIfNeeded();
        page.waitForTimeout(2_000);

        Locator firstVisitCell = patientAppt.getByText("First Visit").first();
        Locator readyToBillBtn = patientAppt.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("Ready to Bill", Pattern.CASE_INSENSITIVE))).first();
        if (firstVisitCell.count() > 0 && firstVisitCell.isVisible()) {
            firstVisitCell.click();
        } else if (readyToBillBtn.count() > 0 && readyToBillBtn.isVisible()) {
            readyToBillBtn.click();
        } else {
            patientAppt.click();
        }
        page.waitForTimeout(2_000);

        Locator billNowBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Bill Now"));
        try {
            billNowBtn.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
        } catch (TimeoutError e) {
            if (readyToBillBtn.count() > 0 && readyToBillBtn.isVisible()) {
                readyToBillBtn.click();
            }
            billNowBtn.waitFor();
        }
        billNowBtn.click();
        page.waitForTimeout(2_000);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Add Item(s)")).click();
        page.waitForTimeout(2_000);

        List<String> queries = dataset.billItemQueries();
        String query = queries.get(ThreadLocalRandom.current().nextInt(queries.size()));
        Locator searchInput = page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Name / Code"));
        searchInput.fill(query);
        searchInput.press("Enter");
        page.waitForTimeout(1_000);

        Locator addItemsDialog = page.locator(".p-dialog, [role='dialog']")
                .filter(new Locator.FilterOptions().setHas(searchInput))
                .last();
        Locator addBtns = addItemsDialog.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName("Add").setExact(true));
        try {
            addBtns.first().waitFor(new Locator.WaitForOptions().setTimeout(8_000));
        } catch (TimeoutError e) {
            query = queries.get(0);
            searchInput.fill(query);
            searchInput.press("Enter");
            addBtns.first().waitFor();
        }

        int addCount = addBtns.count();
        int chosenIdx = ThreadLocalRandom.current().nextInt(addCount);
        Locator chosenAddBtn = addBtns.nth(chosenIdx);
        String rowText = chosenAddBtn.locator("xpath=ancestor::tr").first().innerText().replaceAll("\\s+", " ").trim();
        System.out.println("      Selected bill item (" + (chosenIdx + 1) + "/" + addCount + ") for query '" + query + "': " + rowText);
        chosenAddBtn.scrollIntoViewIfNeeded();
        page.waitForTimeout(2_000);
        chosenAddBtn.click();

        page.waitForTimeout(2_000);
        addItemsDialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Add to bill")).click();
        page.waitForTimeout(2_000);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Commit & Print")).click();
        page.waitForTimeout(2_000);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes")).click();
        page.waitForTimeout(2_000);
        AuthHelper.closePopupTabs(page);
        AuthHelper.dismissModalOverlay(page);
    }
}
