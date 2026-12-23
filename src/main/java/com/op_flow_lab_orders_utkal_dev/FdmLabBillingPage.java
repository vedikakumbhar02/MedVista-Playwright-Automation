package com.op_flow_lab_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowUiFallbacks;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.util.regex.Pattern;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;

/**
 * Completes Front Desk Management billing for Doctor-ordered Lab tests
 * via Appointment List -> Bill Now -> Select Order -> Proceed To Billing -> Commit & Print.
 */
public class FdmLabBillingPage {

    public void billOrderedLabTests(Page page, String uhid, OpFlowContext flowContext) {
        Locator appointmentMenu = page.locator("a").filter(new Locator.FilterOptions().setHasText(Pattern.compile("^Appointment$"))).first();
        if (!appointmentMenu.isVisible()) {
            AuthHelper.openModuleFromHome(page, "Front Desk Management");
        }
        appointmentMenu.waitFor();
        appointmentMenu.hover();
        appointmentMenu.click();
        Locator apptListLink = page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Appointment List"));
        apptListLink.waitFor();
        apptListLink.hover();
        apptListLink.click();

        page.mouse().move(800, 300);
        page.waitForTimeout(1_500);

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
                page.waitForTimeout(1_500);
            }
        }

        patientAppt.scrollIntoViewIfNeeded();
        Locator firstVisitCell = patientAppt.getByText("First Visit").first();
        if (firstVisitCell.count() > 0 && firstVisitCell.isVisible()) {
            firstVisitCell.click();
        } else {
            patientAppt.click();
        }
        page.waitForTimeout(1_500);

        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Bill Now")).click();

        Locator proceedBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Proceed To Billing"));
        Locator commitBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Commit & Print"));
        proceedBtn.or(commitBtn).first().waitFor();

        if (proceedBtn.isVisible()) {
            // Select all billable open-order row(s) (e.g., Lab + Radiology) before Proceed To Billing
            Locator headerCb = page.locator(
                    "table thead p-tableheadercheckbox .p-checkbox-box, table thead p-checkbox .p-checkbox-box, table thead .p-checkbox-box")
                    .first();
            if (headerCb.count() > 0 && headerCb.isVisible() && !headerCb.isDisabled()) {
                String hdrCls = headerCb.getAttribute("class");
                if (hdrCls == null || !hdrCls.contains("p-highlight")) {
                    headerCb.click();
                    page.waitForTimeout(800);
                }
            }
            Locator bodyRows = page.locator("table tbody tr");
            if (bodyRows.count() > 0) {
                int rowCount = bodyRows.count();
                for (int i = 0; i < rowCount; i++) {
                    Locator row = bodyRows.nth(i);
                    boolean alreadyChecked = row.locator(
                            ".p-checkbox-checked, .p-checkbox-box.p-highlight, input[type='checkbox']:checked")
                            .count() > 0;
                    if (!alreadyChecked) {
                        Locator cb = row.locator("p-checkbox .p-checkbox-box, .p-checkbox-box").first();
                        if (cb.count() > 0 && cb.isVisible() && !cb.isDisabled()) {
                            try {
                                cb.click();
                                page.waitForTimeout(300);
                            } catch (Exception ignored) {
                            }
                        }
                    }
                }
            } else if (proceedBtn.isDisabled()) {
                Locator fallbackCb = page.locator(".p-checkbox-box").first();
                if (fallbackCb.count() > 0 && fallbackCb.isVisible()) {
                    fallbackCb.click();
                }
            }
            page.waitForTimeout(800);
            proceedBtn.click();
            commitBtn.waitFor();
        }

        commitBtn.scrollIntoViewIfNeeded();
        commitBtn.click();
        Locator yesBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes"));
        yesBtn.waitFor();
        OpFlowUiFallbacks.clickAndWaitForApi(page, yesBtn, "/confirm/payment", 15_000);
        page.waitForTimeout(1_000);

        AuthHelper.closePopupTabs(page);
        AuthHelper.dismissModalOverlay(page);
        if (flowContext != null) {
            flowContext.fdmBilled = true;
        }
        System.out.println("      Lab Order billed and committed in FDM for UHID: " + uhid);
    }
}
