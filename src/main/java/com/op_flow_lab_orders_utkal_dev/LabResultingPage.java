package com.op_flow_lab_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.LabOrdersDataset;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;

/**
 * Automates Lab Sample Receipt, Dynamic Result Entry, Review, Result Release, and Released verification.
 */
public class LabResultingPage {

    private static final Pattern RANGE_PATTERN = Pattern.compile("<\\s*(\\d+(?:\\.\\d+)?)\\s+(\\d+(?:\\.\\d+)?)\\s*>");

    public void receiveResultAndRelease(Page page, String uhid, String sampleNo, LabOrdersDataset dataset, OpFlowContext OpFlowContext) {
        LabOrdersDataset cfg = dataset != null ? dataset : OpFlowDatasets.getActiveDataset().labOrders();
        AuthHelper.openModuleFromHome(page, "Resulting & Reporting");
        page.waitForTimeout(2_000);

        // 1. Receive Sample At Lab (#/lab-result/internal-sample-receive)
        if (OpFlowContext == null || !OpFlowContext.sampleReceived) {
            Locator barcodeInput = page.locator("input[placeholder='Barcode / Sample ID']").first();
            barcodeInput.waitFor();
            barcodeInput.fill(sampleNo);
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("ADD to Receive List")).click();

            page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(sampleNo))).first().waitFor();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Now")).click();
            if (cfg.receiveComment() != null && !cfg.receiveComment().isBlank()) {
                Locator comment = page.locator("input[placeholder='Receive Comment']").first();
                if (comment.count() > 0 && comment.isVisible()) {
                    comment.fill(cfg.receiveComment());
                }
            }

            // Received By dropdown (p-dropdown index 1 after paginator Rows per page)
            Locator rxByDropdown = page.locator("p-dropdown").nth(1);
            rxByDropdown.click();
            Locator rxOpt = page.locator("[role='option'], li.p-dropdown-item").first();
            rxOpt.waitFor();
            rxOpt.click();

            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Receive Sample(s)")).click();
            page.waitForTimeout(2_000);
            if (OpFlowContext != null) {
                OpFlowContext.sampleReceived = true;
            }
            System.out.println("      Received Sample at Lab: " + sampleNo);
        }

        // 2. Other Lab Resulting -> Resulting Queue -> Enter Results -> Complete Review- Send for Release Result
        if (OpFlowContext == null || !OpFlowContext.labResultReleased) {
            if (OpFlowContext == null || !OpFlowContext.labResultEntered) {
                openLabMenu(page, "#/lab-result/resulting-q");

                searchAndSelectRow(page, uhid, sampleNo);

                Locator resultRows = page.locator("table tr").filter(new Locator.FilterOptions().setHas(page.locator("input.rx-g90")));
                resultRows.first().waitFor();
                int paramCount = resultRows.count();
                for (int i = 0; i < paramCount; i++) {
                    Locator row = resultRows.nth(i);
                    Locator inp = row.locator("input.rx-g90").first();
                    if (inp.count() > 0 && inp.isVisible() && inp.isEnabled()) {
                        String value = computeInRangeResult(row.innerText(), cfg);
                        inp.fill(value);
                    }
                }
                page.waitForTimeout(600);

                page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Complete Review- Send for Release Result")).click();
                page.waitForURL(u -> u.contains("/lab-result/resulting-q"));
                if (OpFlowContext != null) {
                    OpFlowContext.labResultEntered = true;
                }
                System.out.println("      Entered " + paramCount + " lab parameter results and sent for release.");
            }

            // 3. Release Result Queue -> Select -> Check order/table checkbox -> Release Results
            openLabMenu(page, "#/lab-result/internal-release-resulting-q");

            searchAndSelectRow(page, uhid, sampleNo);

            Locator selectAllCb = page.locator("table .p-checkbox-box").first();
            selectAllCb.waitFor();
            selectAllCb.click();
            page.waitForTimeout(500);

            // Preview Report first to verify /lis/lab/reports/generator PDF generation cleanly
            Locator previewReportBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Preview Report"));
            if (previewReportBtn.count() > 0 && previewReportBtn.isVisible() && !previewReportBtn.isDisabled()) {
                previewReportBtn.click();
                page.waitForTimeout(2_000);
                AuthHelper.closePopupTabs(page);
                AuthHelper.dismissModalOverlay(page);
            }

            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Release Results")).click();
            page.waitForTimeout(2_500);

            Locator releaseBlockedToast = page.locator(".p-toast-message")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Release Blocked|Error|Failed|not fully resulted", Pattern.CASE_INSENSITIVE)))
                    .first();
            if (releaseBlockedToast.count() > 0 && releaseBlockedToast.isVisible()) {
                throw new IllegalStateException("Release Results blocked by application validation: "
                        + releaseBlockedToast.innerText().replaceAll("\\s+", " ").trim());
            }

            // 4. Verify in Released Results (#/lab-result/internal-released-result-q)
            openLabMenu(page, "#/lab-result/internal-released-result-q");
            Locator releasedRow = searchQueueRow(page, uhid, sampleNo);
            releasedRow.waitFor();
            if (OpFlowContext != null) {
                OpFlowContext.labResultReleased = true;
            }
            System.out.println("      Lab Result released & verified in Released Results: " + sampleNo);
        }
    }

    private void searchAndSelectRow(Page page, String uhid, String sampleNo) {
        Locator row = searchQueueRow(page, uhid, sampleNo);
        row.waitFor();
        row.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Select")).click();
    }

    private Locator searchQueueRow(Page page, String uhid, String sampleNo) {
        Locator searchBox = page.locator("input[placeholder='Search Patient']").first();
        if (searchBox.count() > 0 && searchBox.isVisible()) {
            searchBox.fill(uhid);
            searchBox.press("Enter");
            page.waitForTimeout(1_500);
        }
        Locator row = page.locator("table tbody tr")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile(uhid + "|" + sampleNo)))
                .first();
        long deadline = System.currentTimeMillis() + 45_000;
        while (!row.isVisible()) {
            if (System.currentTimeMillis() >= deadline) {
                break;
            }
            try {
                row.waitFor(new Locator.WaitForOptions().setTimeout(6_000));
            } catch (TimeoutError ignored) {
                if (searchBox.count() > 0 && searchBox.isVisible()) {
                    searchBox.fill(uhid);
                    searchBox.press("Enter");
                }
                page.waitForTimeout(1_000);
            }
        }
        return row;
    }

    private String computeInRangeResult(String rowText, LabOrdersDataset cfg) {
        String clean = rowText == null ? "" : rowText.replaceAll("\\s+", " ").trim();
        Matcher m = RANGE_PATTERN.matcher(clean);
        if (m.find()) {
            double low = Double.parseDouble(m.group(1));
            double high = Double.parseDouble(m.group(2));
            double mid = Math.round(((low + high) / 2.0) * 10.0) / 10.0;
            return (mid == Math.floor(mid)) ? String.valueOf((long) mid) : String.valueOf(mid);
        }
        Matcher singleUpper = Pattern.compile("<\\s*(\\d+(?:\\.\\d+)?)\\s*>").matcher(clean);
        if (singleUpper.find()) {
            double val = Math.max(1.0, Math.round((Double.parseDouble(singleUpper.group(1)) * 0.5) * 10.0) / 10.0);
            return (val == Math.floor(val)) ? String.valueOf((long) val) : String.valueOf(val);
        }
        String lower = clean.toLowerCase();
        if (lower.contains("morphology") || lower.contains("comment") || lower.contains("impression") || lower.contains("color")) {
            return cfg.defaultTextResult();
        }
        return cfg.defaultNumericResult();
    }

    private void openLabMenu(Page page, String href) {
        Locator sidebar = page.locator("app-sidebar").first();
        if (sidebar.count() > 0 && sidebar.isVisible()) {
            sidebar.hover();
            page.waitForTimeout(300);
        }
        Locator link = page.locator("a[href='" + href + "']").first();
        if (link.count() > 0) {
            link.scrollIntoViewIfNeeded();
            link.click(new Locator.ClickOptions().setForce(true));
        }
        String expectedFragment = href.replace("#", "");
        try {
            page.waitForURL(u -> u.contains(expectedFragment), new Page.WaitForURLOptions().setTimeout(4_000));
        } catch (TimeoutError ignored) {
            page.evaluate("h => { window.location.hash = h; }", href);
            page.waitForURL(u -> u.contains(expectedFragment), new Page.WaitForURLOptions().setTimeout(10_000));
        }
        page.mouse().move(800, 300);
        page.waitForTimeout(1_500);
    }
}
