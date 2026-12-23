package com.op_flow_service_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowContext;
import com.medvista.qa.opflow.OpFlowDatasets;
import com.medvista.qa.opflow.OpFlowDatasets.ServiceOrdersDataset;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.op_flow_medication_orders_utkal_dev.AuthHelper;
import com.op_flow_medication_orders_utkal_dev.PatientRegistrationPage.PatientData;

/**
 * Automates Front Desk Management -> Billing -> New Service Order:
 * 1. Register new synthetic patient directly on New Service Order screen (Add New -> select row).
 * 2. Select Ordering Physician (e.g. Mr. Bhuvi Patil).
 * 3. Dynamically add Lab (PATHOLOGY CHARGES) and Radiology (DIAGNOSTIC CHARGES) items.
 * 4. Add to bill and Commit & Print payment.
 */
public class NewServiceOrderPage {

    private static final Pattern UHID_PATTERN = Pattern.compile("\\b(202\\d{7})\\b");

    public static final class OrderedServicePair {
        private final String labItem;
        private final String radiologyItem;
        public OrderedServicePair(String labItem, String radiologyItem) {
            this.labItem = labItem; this.radiologyItem = radiologyItem;
        }
        public String labItem() { return labItem; }
        public String radiologyItem() { return radiologyItem; }
    }

    public String registerAndSelectPatient(Page page, PatientData data, OpFlowContext OpFlowContext) {
        openNewServiceOrderSearchPage(page);

        Locator firstName = page.locator("#firstName").first();
        firstName.waitFor(new Locator.WaitForOptions().setTimeout(20_000));

        // Salutation
        Locator salDrop = page.locator("p-dropdown#salutation, p-dropdown").first();
        salDrop.click();
        page.waitForTimeout(300);
        String safeTitleRegex = data.title.replaceAll("[^a-zA-Z0-9 .]", "").replace(".", "\\.");
        Locator salOpt = page.locator(".p-dropdown-item")
                .filter(new Locator.FilterOptions().setHasText(
                        Pattern.compile("^\\s*" + safeTitleRegex + "\\s*$", Pattern.CASE_INSENSITIVE)));
        if (salOpt.count() > 0 && salOpt.first().isVisible()) {
            salOpt.first().click();
        } else {
            page.locator(".p-dropdown-item").filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*Mr\\.\\s*$"))).first().click();
        }

        firstName.fill(data.firstName);
        page.locator("#lastName").fill(data.lastName);

        // Gender
        page.locator("p-dropdown#gender").click();
        page.waitForTimeout(300);
        page.locator(".p-dropdown-item")
                .filter(new Locator.FilterOptions().setHasText(
                        Pattern.compile("^\\s*" + data.gender.replaceAll("[^a-zA-Z]", "") + "\\s*$", Pattern.CASE_INSENSITIVE)))
                .first().click();

        // Compute dynamic DOB DD/MM/YYYY from synthetic age
        int ageYears = 30;
        try {
            ageYears = Math.max(18, Math.min(80, Integer.parseInt(data.age)));
        } catch (NumberFormatException ignored) {
        }
        String dobStr = LocalDate.now().minusYears(ageYears).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        Locator dobInput = page.locator("input#icon").first();
        dobInput.click();
        dobInput.fill(dobStr);
        dobInput.press("Tab");

        page.locator("input[placeholder='Mobile']").first().fill(data.mobile);
        Locator emailInput = page.locator("#email").first();
        if (emailInput.isVisible()) {
            emailInput.fill(data.email);
        }

        page.locator("button:has-text('Add New')").first().click();

        Locator patientRow = page.locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(data.firstName))
                .first();
        patientRow.waitFor(new Locator.WaitForOptions().setTimeout(25_000));
        String rowText = patientRow.innerText().replaceAll("\\s+", " ").trim();

        Matcher m = UHID_PATTERN.matcher(rowText);
        if (!m.find()) {
            throw new IllegalStateException("Could not extract generated UHID after Add New. Row text: " + rowText);
        }
        String uhid = m.group(1);
        if (OpFlowContext != null) {
            OpFlowContext.recordPatient(uhid, OpFlowContext.patientId);
        }

        patientRow.click();
        page.waitForURL(u -> u.contains("/new-service-order/ordering/service-orders"),
                new Page.WaitForURLOptions().setTimeout(25_000));
        page.waitForTimeout(1_200);
        System.out.println("      Registered & Selected Patient in New Service Order: " + uhid + " (" + data.firstName + ")");
        return uhid;
    }

    public void openExistingPatientOrder(Page page, String uhid) {
        openNewServiceOrderSearchPage(page);
        Locator mpi = page.locator("#mpi").first();
        mpi.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        mpi.fill(uhid);
        page.locator("button#search").first().click();

        Locator row = page.locator("tbody tr")
                .filter(new Locator.FilterOptions().setHasText(uhid))
                .first();
        row.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
        row.click();
        page.waitForURL(u -> u.contains("/new-service-order/ordering/service-orders"),
                new Page.WaitForURLOptions().setTimeout(25_000));
        page.waitForTimeout(1_200);
    }

    public OrderedServicePair createBillAndCommitLabAndRadiology(
            Page page,
            String uhid,
            ServiceOrdersDataset dataset,
            OpFlowContext OpFlowContext) {
        ServiceOrdersDataset cfg = dataset != null ? dataset : OpFlowDatasets.getActiveDataset().serviceOrders();

        if (!page.url().contains("/new-service-order/ordering/service-orders")) {
            openExistingPatientOrder(page, uhid);
        }

        // 1. Select Ordering Physician (backend search works reliably on single name token)
        Locator phyInput = page.locator("input[placeholder='Type name to search physicians']").first();
        phyInput.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
        phyInput.click();
        String fullTarget = cfg.orderingPhysician().trim();
        String searchQuery = fullTarget.contains(" ") ? fullTarget.split("\\s+")[0] : fullTarget;
        phyInput.fill(searchQuery);
        String matchRegex = fullTarget.replaceAll("[^a-zA-Z0-9 .]", "").replace(".", "\\.").replaceAll("\\s+", "\\\\s+");
        Locator phyOption = page.locator(".p-autocomplete-item, li[role='option']")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile(matchRegex, Pattern.CASE_INSENSITIVE)))
                .first();
        phyOption.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        String phySelectedText = phyOption.innerText().replaceAll("\\s+", " ").trim();
        if (phySelectedText.toLowerCase().contains("no physicians")) {
            throw new IllegalStateException("Ordering physician not found for query '" + searchQuery + "': " + phySelectedText);
        }
        phyOption.click();
        page.waitForTimeout(600);
        System.out.println("      Selected Ordering Physician: " + phySelectedText);

        // 2. Open Add Item(s) dialog
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Add Item(s)")).click();
        Locator dialog = page.locator(".p-dialog")
                .filter(new Locator.FilterOptions().setHas(page.locator("#catalogueItemName")))
                .last();
        dialog.waitFor(new Locator.WaitForOptions().setTimeout(20_000));

        // 3. Add Lab item (PATHOLOGY CHARGES)
        String addedLab = pickAndAddServiceItem(
                page,
                dialog,
                cfg.labCategory(),
                cfg.preferredLabItem(),
                cfg.labItemQueries(),
                cfg);

        // 4. Add Radiology item (DIAGNOSTIC CHARGES)
        String addedRad = pickAndAddServiceItem(
                page,
                dialog,
                cfg.radiologyCategory(),
                cfg.preferredRadiologyItem(),
                cfg.radiologyItemQueries(),
                cfg);

        // 5. Add to bill -> closes dialog and populates billing table
        dialog.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName(Pattern.compile("Add to bill", Pattern.CASE_INSENSITIVE)))
                .first().click();
        dialog.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.DETACHED).setTimeout(20_000));
        page.waitForTimeout(1_500);

        // 6. Commit & Print -> Yes
        Locator commitBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName(Pattern.compile("Commit & Print", Pattern.CASE_INSENSITIVE)))
                .first();
        commitBtn.waitFor(new Locator.WaitForOptions().setTimeout(20_000));
        commitBtn.click();

        Locator confirmDialog = page.locator(".p-dialog, [role='dialog']")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Commit Payment|Confirm", Pattern.CASE_INSENSITIVE)))
                .first();
        confirmDialog.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        confirmDialog.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName(Pattern.compile("^\\s*Yes\\s*$", Pattern.CASE_INSENSITIVE)))
                .first().click();

        page.waitForURL(u -> u.contains("/new-service-order/search-register-patient"),
                new Page.WaitForURLOptions().setTimeout(30_000));
        page.waitForTimeout(1_500);
        AuthHelper.closePopupTabs(page);

        if (OpFlowContext != null) {
            OpFlowContext.labOrderName = addedLab;
            OpFlowContext.radiologyOrderName = addedRad;
            OpFlowContext.labOrdered = true;
            OpFlowContext.radiologyOrdered = true;
            OpFlowContext.fdmBilled = true;
        }
        System.out.println("      Committed Service Order Bill for UHID " + uhid + " | Lab: " + addedLab + " | Radiology: " + addedRad);
        return new OrderedServicePair(addedLab, addedRad);
    }

    private void openNewServiceOrderSearchPage(Page page) {
        if (!page.url().contains("/front-desk-management")) {
            AuthHelper.openModuleFromHome(page, "Front Desk Management");
            page.waitForTimeout(1_200);
        }
        Locator sidebar = page.locator("app-sidebar").first();
        if (sidebar.count() > 0 && sidebar.isVisible()) {
            sidebar.hover();
            page.waitForTimeout(400);
        }
        Locator billingMenu = page.locator("app-sidebar a")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^\\s*Billing\\s*$", Pattern.CASE_INSENSITIVE)))
                .first();
        Locator newServiceLink = page.locator("a[href='#/front-desk-management/billing/new-service-order/search-register-patient']").first();
        if (!newServiceLink.isVisible() && billingMenu.count() > 0 && billingMenu.isVisible()) {
            billingMenu.scrollIntoViewIfNeeded();
            billingMenu.click();
            page.waitForTimeout(500);
        }
        newServiceLink.waitFor(new Locator.WaitForOptions().setTimeout(15_000));
        newServiceLink.scrollIntoViewIfNeeded();
        newServiceLink.click(new Locator.ClickOptions().setForce(true));
        try {
            page.waitForURL(u -> u.contains("/new-service-order/search-register-patient"),
                    new Page.WaitForURLOptions().setTimeout(4_000));
        } catch (TimeoutError ignored) {
            page.evaluate("() => window.location.hash = '#/front-desk-management/billing/new-service-order/search-register-patient'");
        }
        page.mouse().move(900, 120);
        page.waitForTimeout(1_200);
    }

    private String pickAndAddServiceItem(
            Page page,
            Locator dialog,
            String categoryName,
            String preferredQuery,
            List<String> queries,
            ServiceOrdersDataset cfg) {
        Locator catInput = dialog.locator("input[placeholder='Category']").first();
        catInput.waitFor();
        catInput.click();
        catInput.fill(categoryName);
        page.waitForTimeout(600);
        Locator catOpt = page.locator(".p-autocomplete-item, li[role='option']")
                .filter(new Locator.FilterOptions().setHasText(categoryName))
                .first();
        if (catOpt.count() > 0 && catOpt.isVisible()) {
            catOpt.click();
        } else {
            catInput.press("Enter");
        }
        page.waitForTimeout(800);

        List<String> candidates = new ArrayList<>();
        if (preferredQuery != null && !preferredQuery.isBlank()) {
            candidates.add(preferredQuery.trim());
        }
        List<String> shuffled = new ArrayList<>(queries);
        Collections.shuffle(shuffled);
        candidates.addAll(shuffled);

        Locator searchBox = dialog.locator("#catalogueItemName").first();
        for (String q : candidates) {
            searchBox.click();
            searchBox.fill(q);
            searchBox.press("Enter");
            page.waitForTimeout(1_200);

            Locator rows = dialog.locator("tbody tr");
            int rowCount = rows.count();
            List<Integer> validIndices = new ArrayList<>();
            for (int i = 0; i < rowCount; i++) {
                Locator row = rows.nth(i);
                Locator addBtn = row.locator("button:has-text('Add')").first();
                if (addBtn.count() == 0 || !addBtn.isVisible()) {
                    continue;
                }
                String txt = row.innerText().replaceAll("\\s+", " ").trim();
                String upper = txt.toUpperCase();
                if (!upper.contains(categoryName.toUpperCase()) || isExcludedItem(upper, cfg)) {
                    continue;
                }
                validIndices.add(i);
            }
            if (!validIndices.isEmpty()) {
                int pick = validIndices.get(ThreadLocalRandom.current().nextInt(validIndices.size()));
                Locator chosen = rows.nth(pick);
                String chosenText = chosen.innerText().replaceAll("\\s+", " ").replaceAll("\\s+Add$", "").trim();
                chosen.locator("button:has-text('Add')").first().click();
                page.waitForTimeout(700);
                System.out.println("      Added " + categoryName + " item: " + chosenText);
                return chosenText;
            }
        }
        throw new IllegalStateException("No valid item found under category '" + categoryName + "' for queries: " + candidates);
    }

    private boolean isExcludedItem(String upperText, ServiceOrdersDataset cfg) {
        for (String code : cfg.excludedItemCodes()) {
            if (code != null && !code.isBlank() && upperText.contains(code.trim().toUpperCase())) {
                return true;
            }
        }
        for (String kw : cfg.excludedKeywords()) {
            if (kw != null && !kw.isBlank() && upperText.contains(kw.trim().toUpperCase())) {
                return true;
            }
        }
        return false;
    }
}
