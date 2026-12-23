package com.op_flow_radiology_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.RadiologyOrdersDataset;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.util.regex.Pattern;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;

/**
 * Automates the Radiology System (RIS) operational lifecycle:
 * Exam Check-In & Conduct (#/ris/conduct-q),
 * Reporting (#/ris/reporting-q),
 * Report Release (#/ris/releasing-q),
 * and verification in Released Reports (#/ris/rrts).
 */
public class RisConductAndReportPage {

    public boolean hasPatientInConductQueue(Page page, String uhid, int timeoutMs) {
        ensureRisModuleOpen(page);
        openRisMenu(page, "#/ris/conduct-q");
        Locator searchInput = page.locator("input[placeholder='Search Conduct Q']").first();
        searchInput.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        Locator matchingRow = page.locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(uhid))
                .first();
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            searchInput.click();
            searchInput.fill(uhid);
            searchInput.press("Enter");
            try {
                matchingRow.waitFor(new Locator.WaitForOptions().setTimeout(3_000));
                if (matchingRow.isVisible()) {
                    return true;
                }
            } catch (TimeoutError ignored) {
                page.waitForTimeout(1_000);
            }
        }
        return false;
    }

    public void conductRadiologyExam(
            Page page,
            String uhid,
            RadiologyOrdersDataset dataset,
            OpFlowContext OpFlowContext) {
        RadiologyOrdersDataset cfg = dataset != null ? dataset : OpFlowDatasets.getActiveDataset().radiologyOrders();
        ensureRisModuleOpen(page);

        openRisMenu(page, "#/ris/conduct-q");
        Locator row = waitForPatientRowInQueue(page, "Search Conduct Q", uhid);
        String rowText = row.innerText().replaceAll("\\s+", " ").trim();
        System.out.println("      Conduct Q row for " + uhid + ": " + rowText);

        Locator checkInRowBtn = row.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName(Pattern.compile("^\\s*Check In\\s*$", Pattern.CASE_INSENSITIVE)))
                .first();
        if (checkInRowBtn.count() > 0 && checkInRowBtn.isVisible()) {
            checkInRowBtn.click(new Locator.ClickOptions().setForce(true));
            Locator checkInDialog = page.locator(".p-dialog, [role='dialog']")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Check In|Patient Details", Pattern.CASE_INSENSITIVE)))
                    .first();
            checkInDialog.waitFor();
            checkInDialog.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName(Pattern.compile("^\\s*Check In\\s*$", Pattern.CASE_INSENSITIVE)))
                    .first().click();
            checkInDialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
            page.waitForTimeout(1_200);
            if (OpFlowContext != null) {
                OpFlowContext.radiologyCheckedIn = true;
            }
            System.out.println("      RIS Check In completed for UHID: " + uhid);
            row = waitForPatientRowInQueue(page, "Search Conduct Q", uhid);
        }

        if (!page.url().contains("administration-case-sheet")) {
            Locator conductActionBtn = row.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName(Pattern.compile("Conduct|View|Resume", Pattern.CASE_INSENSITIVE)))
                    .first();
            if (conductActionBtn.count() > 0 && conductActionBtn.isVisible()) {
                conductActionBtn.click(new Locator.ClickOptions().setForce(true));
            } else {
                row.locator("button").first().click(new Locator.ClickOptions().setForce(true));
            }
            page.waitForTimeout(1_200);

            Locator startConductDialogBtn = page.locator(".p-dialog button, [role='dialog'] button")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Start-Conduct|Continue", Pattern.CASE_INSENSITIVE)))
                    .first();
            if (startConductDialogBtn.count() > 0 && startConductDialogBtn.isVisible()) {
                startConductDialogBtn.click();
            }
        }

        page.waitForURL(u -> u.contains("administration-case-sheet") || u.contains("/ris/conduct-q/"),
                new Page.WaitForURLOptions().setTimeout(25_000));
        page.waitForTimeout(1_000);

        Locator editableNotes = page.locator(".ql-editor[contenteditable='true']").first();
        if (editableNotes.count() > 0 && editableNotes.isVisible()) {
            editableNotes.click();
            page.keyboard().type(cfg.conductRemark());
        }

        Locator nowBtn = page.locator("button").filter(new Locator.FilterOptions()
                .setHasText(Pattern.compile("^\\s*Now\\s*$", Pattern.CASE_INSENSITIVE))).first();
        if (nowBtn.count() > 0 && nowBtn.isVisible()) {
            nowBtn.click();
            page.waitForTimeout(400);
        }

        Locator markConductedBtn = page.locator("button").filter(new Locator.FilterOptions()
                .setHasText(Pattern.compile("Mark Conducted", Pattern.CASE_INSENSITIVE))).first();
        markConductedBtn.waitFor();
        markConductedBtn.click();

        Locator confirmDialog = page.locator(".p-dialog, [role='dialog']")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Mark Conducted|Confirm", Pattern.CASE_INSENSITIVE)))
                .first();
        confirmDialog.waitFor();
        confirmDialog.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName(Pattern.compile("^\\s*Yes\\s*$", Pattern.CASE_INSENSITIVE)))
                .first().click();

        page.waitForURL(u -> u.endsWith("/ris/conduct-q") || (u.contains("/ris/conduct-q") && !u.contains("administration-case-sheet")),
                new Page.WaitForURLOptions().setTimeout(25_000));
        page.waitForTimeout(1_000);

        if (OpFlowContext != null) {
            OpFlowContext.radiologyConducted = true;
        }
        System.out.println("      RIS Exam Marked Conducted for UHID: " + uhid);
    }

    public void reportAndReleaseRadiology(
            Page page,
            String uhid,
            RadiologyOrdersDataset dataset,
            OpFlowContext OpFlowContext) {
        RadiologyOrdersDataset cfg = dataset != null ? dataset : OpFlowDatasets.getActiveDataset().radiologyOrders();
        ensureRisModuleOpen(page);

        if (OpFlowContext == null || !OpFlowContext.radiologyReported) {
            openRisMenu(page, "#/ris/reporting-q");
            Locator reportRow = waitForPatientRowInQueue(page, "Search Report Q", uhid);
            reportRow.locator("button").first().click(new Locator.ClickOptions().setForce(true));
            page.waitForURL(u -> u.contains("/ris/reporting-q/ris-result"),
                    new Page.WaitForURLOptions().setTimeout(25_000));
            page.waitForTimeout(1_200);

            Locator editor = page.locator(".ql-editor[contenteditable='true']").first();
            editor.waitFor();
            editor.click();
            page.keyboard().type(cfg.reportNotes());

            Locator resultTypeDropdown = page.locator("p-dropdown")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Result Type", Pattern.CASE_INSENSITIVE)))
                    .first();
            if (resultTypeDropdown.count() > 0 && resultTypeDropdown.isVisible()) {
                resultTypeDropdown.click();
                page.waitForTimeout(500);
                String targetResultType = (cfg.resultType() != null && !cfg.resultType().isBlank())
                        ? cfg.resultType().trim()
                        : "Normal";
                Locator matchingOption = page.locator(".p-dropdown-item")
                        .filter(new Locator.FilterOptions().setHasText(
                                Pattern.compile("^\\s*" + targetResultType.replaceAll("[^a-zA-Z0-9 _-]", "") + "\\s*$", Pattern.CASE_INSENSITIVE)))
                        .first();
                if (matchingOption.count() > 0 && matchingOption.isVisible()) {
                    matchingOption.click();
                } else {
                    page.locator(".p-dropdown-item").first().click();
                }
                page.waitForTimeout(500);
            }

            Locator saveBtn = page.locator("button")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*Save\\s*$", Pattern.CASE_INSENSITIVE)))
                    .first();
            Locator reportCompleteBtn = page.locator("button")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Report Complete", Pattern.CASE_INSENSITIVE)))
                    .first();
            if (saveBtn.count() > 0 && saveBtn.isVisible()) {
                saveBtn.click();
            }
            reportCompleteBtn.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
            reportCompleteBtn.click();

            Locator completeConfirm = page.locator(".p-dialog, [role='dialog']")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Complete Orders|Confirm", Pattern.CASE_INSENSITIVE)))
                    .first();
            completeConfirm.waitFor();
            completeConfirm.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName(Pattern.compile("^\\s*Yes\\s*$", Pattern.CASE_INSENSITIVE)))
                    .first().click();
            completeConfirm.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED));
            page.waitForTimeout(1_200);

            if (OpFlowContext != null) {
                OpFlowContext.radiologyReported = true;
            }
            System.out.println("      RIS Report Saved & Completed for UHID: " + uhid);
        }

        openRisMenu(page, "#/ris/releasing-q");
        Locator releaseRow = waitForPatientRowInQueue(page, "Search Release Q", uhid);
        releaseRow.locator("button").first().click(new Locator.ClickOptions().setForce(true));
        page.waitForURL(u -> u.contains("/ris/releasing-q/ris-result"),
                new Page.WaitForURLOptions().setTimeout(25_000));
        page.waitForTimeout(1_200);

        Locator releaseCompleteBtn = page.locator("button")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Release Complete", Pattern.CASE_INSENSITIVE)))
                .first();
        releaseCompleteBtn.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
        releaseCompleteBtn.click();

        try {
            Locator yesBtn = page.locator(".p-dialog button, [role='dialog'] button")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*Yes\\s*$", Pattern.CASE_INSENSITIVE)))
                    .first();
            yesBtn.waitFor(new Locator.WaitForOptions().setTimeout(3_000));
            yesBtn.click();
        } catch (TimeoutError ignored) {
        }

        page.waitForURL(u -> u.endsWith("/ris/releasing-q") || (u.contains("/ris/releasing-q") && !u.contains("ris-result")),
                new Page.WaitForURLOptions().setTimeout(25_000));
        page.waitForTimeout(1_000);

        openRisMenu(page, "#/ris/rrts");
        Locator releasedRow = waitForPatientRowInQueue(page, "Search Released Reports", uhid);
        String releasedText = releasedRow.innerText().replaceAll("\\s+", " ").trim();
        if (!releasedText.toUpperCase().contains("RELEASED")) {
            throw new IllegalStateException("Expected RELEASED status in Released Reports Q for UHID " + uhid + ", got: " + releasedText);
        }
        if (OpFlowContext != null) {
            OpFlowContext.radiologyReportReleased = true;
        }
        System.out.println("      Verified Radiology Report RELEASED in Released Reports Q for UHID: " + uhid);
    }

    private void ensureRisModuleOpen(Page page) {
        if (!page.url().contains("/ris/")) {
            AuthHelper.openModuleFromHome(page, "Radiology System");
            page.waitForTimeout(1_200);
        }
    }

    private void openRisMenu(Page page, String href) {
        Locator sidebar = page.locator("app-sidebar").first();
        if (sidebar.count() > 0 && sidebar.isVisible()) {
            sidebar.hover();
            page.waitForTimeout(400);
        }
        Locator link = page.locator("a[href='" + href + "']").first();
        link.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        link.scrollIntoViewIfNeeded();
        link.click(new Locator.ClickOptions().setForce(true));
        String expectedFragment = href.replace("#", "");
        try {
            page.waitForURL(u -> u.contains(expectedFragment),
                    new Page.WaitForURLOptions().setTimeout(4_000));
        } catch (TimeoutError ignored) {
            page.evaluate("h => { window.location.hash = h; }", href);
            page.waitForURL(u -> u.contains(expectedFragment),
                    new Page.WaitForURLOptions().setTimeout(10_000));
        }
        page.mouse().move(900, 120);
        page.waitForTimeout(1_200);
    }

    private Locator waitForPatientRowInQueue(Page page, String searchPlaceholder, String uhid) {
        Locator searchInput = page.locator("input[placeholder='" + searchPlaceholder + "']").first();
        searchInput.waitFor(new Locator.WaitForOptions().setTimeout(20_000));

        Locator matchingRow = page.locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(uhid))
                .first();

        long deadline = System.currentTimeMillis() + 45_000;
        while (System.currentTimeMillis() < deadline) {
            searchInput.click();
            searchInput.fill(uhid);
            searchInput.press("Enter");
            try {
                matchingRow.waitFor(new Locator.WaitForOptions().setTimeout(4_000));
                if (matchingRow.isVisible()) {
                    return matchingRow;
                }
            } catch (TimeoutError ignored) {
                page.waitForTimeout(1_500);
            }
        }
        throw new IllegalStateException("UHID " + uhid + " did not appear in RIS queue (" + searchPlaceholder + ") within 45s.");
    }
}
