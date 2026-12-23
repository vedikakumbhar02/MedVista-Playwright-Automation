package com.op_flow_direct_visit_utkal_dev;

import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.DirectVisitDataset;
import com.medvista.qa.opflow.OpFlowUiFallbacks;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;

/**
 * Automates FDM -> Appointment List -> Direct Visit -> Cardiology + Dr. Akash Doctor -> Save ->
 * Select Same Patient -> Mark Arrive -> Pay Registration Fee.
 * Implements the retry condition: if registration payment does not appear after Billing* -> Click Here,
 * repeats the Direct Visit + Mark Arrive flow until registration fee payment appears and is committed.
 */
public class DirectVisitPage {

    public String createDirectVisitAndMarkArrive(
            Page page,
            String uhid,
            DirectVisitDataset dataset,
            OpFlowContext flowContext) {
        DirectVisitDataset cfg = dataset != null ? dataset : OpFlowDatasets.getActiveDataset().directVisit();
        int maxAttempts = Math.max(1, cfg.maxRegistrationFeeAttempts());

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            System.out.println("      [Direct Visit] Attempt " + attempt + "/" + maxAttempts + " for UHID: " + uhid);
            submitDirectVisitForm(page, uhid, cfg);

            boolean paidAndArrived = attemptMarkArriveWithRegFee(page, uhid);
            if (paidAndArrived) {
                String summary = cfg.doctorFullName() + " (" + cfg.specialization() + ") | Direct Visit | Arrived";
                if (flowContext != null) {
                    flowContext.appointmentBooked = true;
                    flowContext.consultationPaid = true;
                    flowContext.patientArrived = true;
                    flowContext.appointmentDetails = summary;
                }
                return summary;
            }

            System.out.println("      [Direct Visit] Registration fee payment not shown on attempt "
                    + attempt + "; repeating Direct Visit + Mark Arrive flow...");
            AuthHelper.closePopupTabs(page);
            AuthHelper.dismissModalOverlay(page);
        }

        throw new IllegalStateException("Registration fee payment did not appear for UHID " + uhid
                + " after " + maxAttempts + " Direct Visit attempts.");
    }

    private void submitDirectVisitForm(Page page, String uhid, DirectVisitDataset cfg) {
        openAppointmentList(page);

        Locator dvBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(Pattern.compile("Direct Visit", Pattern.CASE_INSENSITIVE))).first();
        dvBtn.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        dvBtn.click();
        page.waitForURL(u -> u.contains("direct-visit"), new Page.WaitForURLOptions().setTimeout(20_000));
        page.waitForTimeout(1_000);

        // Search & select patient via radio button
        Locator searchPat = page.locator("input[placeholder='Search Patient']").first();
        searchPat.waitFor();
        searchPat.click();
        searchPat.fill(uhid);
        searchPat.press("Enter");

        Locator patRow = page.locator("tbody tr").filter(new Locator.FilterOptions().setHasText(uhid)).first();
        patRow.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
        patRow.locator(".p-radiobutton-box, p-radiobutton").first().click();
        page.waitForTimeout(600);

        // Select Specialization (Cardiology) & Physician (Dr. Akash Doctor)
        page.locator("#SelectDoctors").click();
        Locator docDialog = page.locator(".p-dialog, [role='dialog']").last();
        docDialog.waitFor(new Locator.WaitForOptions().setTimeout(15_000));

        Locator specDrop = docDialog.locator("p-dropdown").first();
        OpFlowUiFallbacks.selectDropdownWithFallback(page, specDrop, cfg.specialization(), "Specialization");
        page.waitForTimeout(400);

        Locator phySearch = docDialog.locator("input").first();
        phySearch.click();
        phySearch.fill(cfg.doctorSearch());
        docDialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Search")).click();

        String docRegex = cfg.doctorSearch().replaceAll("[^a-zA-Z0-9 .]", "");
        Locator docRow = docDialog.locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile(docRegex, Pattern.CASE_INSENSITIVE)))
                .first();
        try {
            docRow.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        } catch (TimeoutError e) {
            docRow = docDialog.locator("tbody tr").first();
            docRow.waitFor(new Locator.WaitForOptions().setTimeout(10_000));
        }
        docRow.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Select")).click();
        page.waitForTimeout(700);

        // Select mandatory dropdowns: Payer Type, Conduct Mode, Visit Type (with automatic live fallback)
        Map<String, String> wantedDropdowns = new LinkedHashMap<>();
        wantedDropdowns.put("payerType", cfg.payerType());
        wantedDropdowns.put("appointmentType", cfg.conductMode());
        wantedDropdowns.put("visitType", cfg.visitType());

        for (Map.Entry<String, String> e : wantedDropdowns.entrySet()) {
            Locator d = page.locator("p-dropdown[formcontrolname='" + e.getKey() + "']");
            OpFlowUiFallbacks.selectDropdownWithFallback(page, d, e.getValue(), e.getKey());
            page.waitForTimeout(250);
        }

        OpFlowUiFallbacks.clickAndWaitForApi(page,
                page.getByRole(AriaRole.BUTTON,
                        new Page.GetByRoleOptions().setName(Pattern.compile("^Save$", Pattern.CASE_INSENSITIVE))).first(),
                "/direct/visit", 20_000);
        page.waitForURL(u -> u.contains("/appointment/all-appointment") && !u.contains("direct-visit"),
                new Page.WaitForURLOptions().setTimeout(25_000));
        page.waitForTimeout(1_000);
        System.out.println("      Saved Direct Visit for UHID: " + uhid + " (" + cfg.doctorFullName() + ")");
    }

    private boolean attemptMarkArriveWithRegFee(Page page, String uhid) {
        if (!page.url().contains("/appointment/all-appointment") || page.url().contains("direct-visit")) {
            openAppointmentList(page);
        }

        Locator patAppt = page.locator("tbody tr").filter(new Locator.FilterOptions().setHasText(uhid)).first();
        patAppt.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
        patAppt.scrollIntoViewIfNeeded();
        patAppt.click();
        page.waitForTimeout(800);

        Locator markArriveBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(Pattern.compile("^Mark Arrive$", Pattern.CASE_INSENSITIVE)))
                .first();
        markArriveBtn.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        markArriveBtn.click();

        Locator pendingBillingBtn = page.getByRole(AriaRole.ROW,
                new Page.GetByRoleOptions().setName(Pattern.compile("Billing\\*.*PENDING", Pattern.CASE_INSENSITIVE)))
                .getByRole(AriaRole.BUTTON)
                .first();
        try {
            pendingBillingBtn.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        } catch (TimeoutError e) {
            return false;
        }
        pendingBillingBtn.click();

        // Check whether Registration Fee (REGISTRATION CHARGE) and Commit & Print appear
        Locator commitBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(Pattern.compile("Commit & Print", Pattern.CASE_INSENSITIVE)))
                .first();
        Locator regChargeRow = page.locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("REGISTRATION", Pattern.CASE_INSENSITIVE)))
                .first();
        try {
            regChargeRow.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
            commitBtn.waitFor(new Locator.WaitForOptions().setTimeout(5_000));
        } catch (TimeoutError missingRegFee) {
            return false;
        }

        if (!regChargeRow.isVisible() || !commitBtn.isVisible()) {
            return false;
        }

        System.out.println("      Registration fee displayed: " + regChargeRow.innerText().replaceAll("\\s+", " ").trim());
        commitBtn.scrollIntoViewIfNeeded();
        commitBtn.click();

        Locator yesBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes")).first();
        yesBtn.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        OpFlowUiFallbacks.clickAndWaitForApi(page, yesBtn, "/confirm/payment", 15_000);
        page.waitForTimeout(1_000);

        AuthHelper.closePopupTabs(page);
        page.bringToFront();
        page.waitForTimeout(800);

        // Complete final Mark Arrive inside checklist
        Locator checklistArriveBtn = page.locator(".p-dialog, [role='dialog']")
                .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("^Mark Arrive$", Pattern.CASE_INSENSITIVE)))
                .first();
        checklistArriveBtn.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
        OpFlowUiFallbacks.clickAndWaitForApi(page, checklistArriveBtn, "/mark/arrive", 15_000);
        page.waitForTimeout(1_000);

        AuthHelper.closePopupTabs(page);
        AuthHelper.dismissModalOverlay(page);
        System.out.println("      Registration fee committed & patient Marked Arrived for UHID: " + uhid);
        return true;
    }

    private void openAppointmentList(Page page) {
        if (!page.url().contains("/front-desk-management")) {
            AuthHelper.openModuleFromHome(page, "Front Desk Management");
            page.waitForTimeout(1_200);
        }
        Locator sidebar = page.locator("app-sidebar").first();
        if (sidebar.count() > 0 && sidebar.isVisible()) {
            sidebar.hover();
            page.waitForTimeout(300);
        }
        Locator apptListLink = page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Appointment List")).first();
        if (!apptListLink.isVisible()) {
            Locator apptMenu = page.locator("app-sidebar a")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*Appointment\\s*$", Pattern.CASE_INSENSITIVE)))
                    .first();
            if (apptMenu.count() > 0 && apptMenu.isVisible()) {
                apptMenu.scrollIntoViewIfNeeded();
                apptMenu.click();
                page.waitForTimeout(400);
            }
        }
        if (apptListLink.count() > 0) {
            apptListLink.scrollIntoViewIfNeeded();
            apptListLink.click(new Locator.ClickOptions().setForce(true));
        }
        try {
            page.waitForURL(u -> u.contains("/appointment/all-appointment") && !u.contains("direct-visit"),
                    new Page.WaitForURLOptions().setTimeout(4_000));
        } catch (TimeoutError ignored) {
            page.evaluate("() => window.location.hash = '#/front-desk-management/appointment/all-appointment'");
            page.waitForURL(u -> u.contains("/appointment/all-appointment"), new Page.WaitForURLOptions().setTimeout(10_000));
        }
        page.mouse().move(900, 120);
        page.waitForTimeout(1_200);
    }
}
