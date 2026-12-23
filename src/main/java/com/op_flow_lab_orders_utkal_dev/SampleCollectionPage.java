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
 * Automates Phlebotomy Sample Collection, Sample Number capture, and Sample Dispatch.
 */
public class SampleCollectionPage {

    private static final Pattern SAMPLE_NO_PATTERN = Pattern.compile("\\b(SN\\d+)\\b");

    public String collectAndDispatchSample(Page page, String uhid, LabOrdersDataset dataset, OpFlowContext OpFlowContext) {
        LabOrdersDataset cfg = dataset != null ? dataset : OpFlowDatasets.getActiveDataset().labOrders();
        AuthHelper.openModuleFromHome(page, "Sample Collection");
        page.waitForTimeout(2_000);

        // 1. Sample Collection Queue -> Search UHID -> Select -> Collect Sample For Selected Tests -> Mark As Sample Collected
        if (OpFlowContext == null || !OpFlowContext.sampleCollected) {
            Locator searchInput = page.locator("input[placeholder='Search Patient']").first();
            searchInput.waitFor();
            searchInput.fill(uhid);
            Locator searchBtn = page.locator("button:has-text('Search')").first();
            if (searchBtn.count() > 0 && searchBtn.isVisible()) {
                searchBtn.click();
            }

            Locator scRow = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(uhid))).first();
            long deadline = System.currentTimeMillis() + 60_000;
            while (!scRow.isVisible()) {
                if (System.currentTimeMillis() >= deadline) {
                    scRow.waitFor();
                    break;
                }
                try {
                    scRow.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
                } catch (TimeoutError ignored) {
                    if (searchBtn.count() > 0 && searchBtn.isVisible()) {
                        searchBtn.click();
                    }
                    page.waitForTimeout(1_000);
                }
            }
            scRow.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Select")).click();
            page.waitForURL(u -> u.contains("/phlebotomy/test"));
            page.locator("table tbody tr").first().waitFor();
            page.waitForTimeout(800);

            Locator collectSelectedBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Collect Sample For Selected Tests"));
            collectSelectedBtn.waitFor();
            collectSelectedBtn.click();

            page.waitForURL(u -> u.contains("/phlebotomy/collect-sample"));
            Locator remark = page.locator("input[placeholder='Collection Remark']").first();
            if (remark.count() > 0 && remark.isVisible() && cfg.collectionRemark() != null) {
                remark.fill(cfg.collectionRemark());
            }
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Mark As Sample Collected")).click();
            page.waitForURL(u -> u.contains("/phlebotomy/sample-collection"));
            if (OpFlowContext != null) {
                OpFlowContext.sampleCollected = true;
            }
            System.out.println("      Sample collected for UHID: " + uhid);
        }

        // 2. Sample Collection Report -> capture generated Sample Number (SN...)
        String sampleNo = (OpFlowContext != null && OpFlowContext.sampleNumber != null && !OpFlowContext.sampleNumber.isBlank())
                ? OpFlowContext.sampleNumber
                : captureSampleNumber(page, uhid);
        if (OpFlowContext != null) {
            OpFlowContext.sampleNumber = sampleNo;
        }
        System.out.println("      Captured Sample Number: " + sampleNo);

        // 3. Sample Dispatch Queue -> Add Sample -> Now -> Dispatch Sample(s)
        if (OpFlowContext == null || !OpFlowContext.sampleDispatched) {
            page.locator("a[href='#/phlebotomy/ext-dispatch-q']").first().click();
            page.mouse().move(800, 300);
            Locator barcodeInput = page.locator("input[placeholder='Barcode / Sample ID']").first();
            barcodeInput.waitFor();
            barcodeInput.fill(sampleNo);
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("ADD to Dispatch List")).click();

            page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(sampleNo))).first().waitFor();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Now")).click();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Dispatch Sample(s)")).click();
            page.waitForTimeout(2_000);
            if (OpFlowContext != null) {
                OpFlowContext.sampleDispatched = true;
            }
            System.out.println("      Dispatched Sample: " + sampleNo);
        }
        return sampleNo;
    }

    private String captureSampleNumber(Page page, String uhid) {
        page.locator("a[href='#/phlebotomy/sample-collection-report']").first().click();
        page.mouse().move(800, 300);
        page.waitForTimeout(2_000);
        Locator reportRow = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile(uhid))).first();
        reportRow.waitFor();
        String rowText = reportRow.innerText().replaceAll("\\s+", " ").trim();
        Matcher m = SAMPLE_NO_PATTERN.matcher(rowText);
        if (!m.find()) {
            throw new IllegalStateException("Could not find Sample Number (SN...) in Sample Collection Report row: " + rowText);
        }
        return m.group(1);
    }
}
