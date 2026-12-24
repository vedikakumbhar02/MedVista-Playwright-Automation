package com.medvista.qa.ui.pages.clinical;

import com.medvista.qa.ui.base.BasePage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Clinical Station Case Sheet Workbench (#/inpatient/clinical-station/clinical-station-casesheet/patient-detail).
 */
public class ClinicalCaseSheetPage extends BasePage {

    private final Locator orderBasketBtn;
    private final Locator otherActionsBtn;

    public ClinicalCaseSheetPage(Page page) {
        super(page);
        this.orderBasketBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Order Basket").setExact(false));
        this.otherActionsBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Other Actions").setExact(false));
    }

    public boolean isLoaded() {
        return (currentUrl().contains("casesheet") || currentUrl().contains("patient-detail")
                || currentUrl().contains("clinical-station")) && orderBasketBtn.isVisible();
    }

    public ClinicalCaseSheetPage waitUntilLoaded() {
        orderBasketBtn.waitFor(new Locator.WaitForOptions()
                .setState(com.microsoft.playwright.options.WaitForSelectorState.VISIBLE));
        waitForAngularSettled();
        sidebar().ensureCollapsedAndMovePointerClear();
        return this;
    }

    public ClinicalCaseSheetPage openOrderBasket() {
        Allure.step("Open Clinical Order Basket modal", () -> {
            orderBasketBtn.click();
            dialog().waitForVisible();
        });
        return this;
    }

    public ClinicalCaseSheetPage openClinicalTab(String tabName) {
        Allure.step("Switch Case Sheet tab to: " + tabName, () -> {
            page.getByText(tabName, new Page.GetByTextOptions().setExact(false)).first().click();
            waitForAngularSettled();
        });
        return this;
    }

    public ClinicalCaseSheetPage openOtherAction(String actionLabel) {
        Allure.step("Trigger Other Action: " + actionLabel, () -> {
            otherActionsBtn.click();
            page.locator(".p-menu, .p-tieredmenu, [role='menu']")
                    .getByText(actionLabel, new Locator.GetByTextOptions().setExact(false))
                    .first()
                    .click();
            waitForAngularSettled();
        });
        return this;
    }

    public ClinicalCaseSheetPage openInitiateDischargeDialog() {
        openOtherAction("Initiate Discharge");
        dialog().waitForVisible();
        return this;
    }

    public ClinicalCaseSheetPage submitInitiateClinicalDischarge(String dischargeType, String dischargeReason) {
        return Allure.step("Submit Initiate Clinical Discharge dialog", () -> {
            openInitiateDischargeDialog();
            Locator modal = dialog().root();
            if (dischargeType != null && !dischargeType.isEmpty()) {
                dropdown().selectByLabel("Discharge Type", dischargeType);
            }
            if (dischargeReason != null && !dischargeReason.isEmpty()) {
                dropdown().selectByLabel("Reason For Discharge", dischargeReason);
            }
            modal.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName("Initiate Clinical Discharge").setExact(false))
                    .first().click();
            waitForAngularSettled();
            return this;
        });
    }

    public ClinicalCaseSheetPage openOfflineOrdersTab(String orderCategory) {
        openClinicalTab("Offline Orders");
        if (orderCategory != null && !orderCategory.isEmpty()) {
            page.locator("[role='tab'], a, button, span")
                    .filter(new Locator.FilterOptions().setHasText(orderCategory))
                    .first().click();
            waitForAngularSettled();
        }
        return this;
    }

    /**
     * Places medication orders from Admit Assessment -> #PLAN_MO.
     */
    public ClinicalCaseSheetPage placeMedicationOrders(List<String> medicationNames, String frequencyLabel) {
        return Allure.step("Place medication orders: " + medicationNames, () -> {
            page.getByLabel("Admit Assessment", new Page.GetByLabelOptions().setExact(true)).click();
            waitForAngularSettled();
            page.locator("#PLAN_MO").click();
            waitForAngularSettled();

            Locator searchMedInput = page.getByPlaceholder("Search Medication").first();
            for (int i = 0; i < medicationNames.size(); i++) {
                String medName = medicationNames.get(i);
                if (searchMedInput.isVisible()) {
                    searchMedInput.click();
                    searchMedInput.fill("");
                    searchMedInput.pressSequentially(medName, new Locator.PressSequentiallyOptions().setDelay(40));
                    waitForAngularSettled();
                }
                page.getByText(medName, new Page.GetByTextOptions().setExact(false)).first().click();
                waitForAngularSettled();

                Locator freqTrigger = page.locator("p-dropdown")
                        .filter(new Locator.FilterOptions().setHasText("Select Frequency"))
                        .getByLabel("dropdown trigger")
                        .first();
                if (freqTrigger.isVisible()) {
                    freqTrigger.click();
                } else {
                    page.getByText("Frequency*", new Page.GetByTextOptions().setExact(false)).first().click();
                }
                page.locator(".p-dropdown-item, [role='option']")
                        .filter(new Locator.FilterOptions().setHasText(frequencyLabel))
                        .first()
                        .click();
                waitForAngularSettled();

                // Fill required Duration* field if empty
                Locator durationInput = page.locator("#minmax-buttons input, input#minmax-buttons").first();
                if (durationInput.isVisible()) {
                    String currentVal = durationInput.inputValue();
                    if (currentVal == null || currentVal.trim().isEmpty()) {
                        durationInput.click();
                        durationInput.fill("1");
                        durationInput.press("Tab");
                    }
                }

                boolean isLast = (i == medicationNames.size() - 1);
                if (isLast) {
                    page.getByRole(AriaRole.BUTTON,
                            new Page.GetByRoleOptions().setName("SaveExit").setExact(false)).first().click();
                } else {
                    page.getByRole(AriaRole.BUTTON,
                            new Page.GetByRoleOptions().setName(Pattern.compile("Save$"))).first().click();
                }
                waitForAngularSettled();
            }
            return this;
        });
    }

    /**
     * Places laboratory orders from #PLAN_LO.
     */
    public ClinicalCaseSheetPage placeLabOrders(List<String> labItemNames) {
        return Allure.step("Place lab orders: " + labItemNames, () -> {
            page.locator("#PLAN_LO").click();
            waitForAngularSettled();
            for (String labItem : labItemNames) {
                Locator row = page.getByRole(AriaRole.ROW)
                        .filter(new Locator.FilterOptions().setHasText(labItem))
                        .first();
                row.locator("p-tablecheckbox div, .p-checkbox-box, div").nth(2).click();
            }
            page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("SaveExit").setExact(false)).first().click();
            waitForAngularSettled();
            return this;
        });
    }

    /**
     * Places radiology orders from #PLAN_RO.
     */
    public ClinicalCaseSheetPage placeRadiologyOrders(List<String> radiologyItemNames) {
        return Allure.step("Place radiology orders: " + radiologyItemNames, () -> {
            page.locator("#PLAN_RO").click();
            waitForAngularSettled();
            for (String radItem : radiologyItemNames) {
                Locator row = page.getByRole(AriaRole.ROW)
                        .filter(new Locator.FilterOptions().setHasText(radItem))
                        .first();
                row.locator("p-tablecheckbox div, .p-checkbox-box").nth(2).click();
            }
            page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("SaveExit").setExact(false)).first().click();
            waitForAngularSettled();
            return this;
        });
    }

    /**
     * Opens Order Basket and submits all staged orders, waiting for submission to complete.
     */
    public ClinicalCaseSheetPage submitOrderBasket() {
        return Allure.step("Submit all staged orders from Order Basket", () -> {
            orderBasketBtn.click();
            waitForAngularSettled();
            Locator submitBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("SubmitOrder").setExact(false)).first();
            submitBtn.waitFor(new Locator.WaitForOptions()
                    .setState(com.microsoft.playwright.options.WaitForSelectorState.VISIBLE));
            submitBtn.click();
            // Wait for Order Basket modal to close so the submit POST completes before switching roles
            try {
                submitBtn.waitFor(new Locator.WaitForOptions()
                        .setState(com.microsoft.playwright.options.WaitForSelectorState.HIDDEN)
                        .setTimeout(15_000));
            } catch (Exception ignored) {
                // Fall through to angular settle wait
            }
            waitForAngularSettled();
            page.waitForTimeout(1_500);
            return this;
        });
    }

    /**
     * Receives dispensed pharmacy indents via EMAR -> Indent-Receive tab.
     */
    public ClinicalCaseSheetPage receivePharmacyIndentViaEmar() {
        return Allure.step("Receive dispensed pharmacy indent via EMAR -> Indent-Receive", () -> {
            page.getByLabel("EMAR").click();
            waitForAngularSettled();
            page.getByRole(AriaRole.TAB,
                    new Page.GetByRoleOptions().setName("Indent-Receive").setExact(false)).click();
            waitForAngularSettled();
            page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Receive").setExact(true)).first().click();
            waitForAngularSettled();
            Locator confirmReceive = page.locator(".p-dialog, [role='dialog']")
                    .getByRole(AriaRole.BUTTON,
                            new Locator.GetByRoleOptions().setName("Receive").setExact(false))
                    .first();
            try {
                confirmReceive.waitFor(new Locator.WaitForOptions().setTimeout(5_000));
                if (confirmReceive.isVisible()) {
                    confirmReceive.click();
                    waitForAngularSettled();
                    page.waitForTimeout(1_000);
                }
            } catch (Exception ignored) {
                // No secondary confirmation modal
            }
            return this;
        });
    }

    /**
     * Triggers Other Actions -> Intimate Discharge from the Case Sheet split-button.
     */
    public ClinicalCaseSheetPage intimateDischargeViaOtherActions(String remarks) {
        return Allure.step("Intimate Discharge via Other Actions", () -> {
            page.locator("p-splitbutton").getByRole(AriaRole.BUTTON).nth(1).click();
            Locator intimateMenu = page.getByLabel("Intimate Discharge").locator("a").first();
            try {
                intimateMenu.waitFor(new Locator.WaitForOptions().setTimeout(5_000));
            } catch (Exception ignored) {
                intimateMenu = page.locator(".p-menu, .p-tieredmenu, [role='menu']")
                        .getByText("Intimate Discharge", new Locator.GetByTextOptions().setExact(false))
                        .first();
                if (!intimateMenu.isVisible()) {
                    return this;
                }
            }
            if (intimateMenu.isVisible()) {
                intimateMenu.click();
                waitForAngularSettled();
                Locator dialogRoot = page.locator(".p-dialog, [role='dialog']").first();
                dialogRoot.waitFor(new Locator.WaitForOptions().setTimeout(5_000));
                Locator remarksInput = dialogRoot.getByLabel("Remarks").first();
                if (!remarksInput.isVisible()) {
                    remarksInput = dialogRoot.locator("textarea, input[type='text']").first();
                }
                if (remarksInput.isVisible()) {
                    remarksInput.fill(remarks != null ? remarks : "Automated discharge intimation");
                }
                dialogRoot.getByRole(AriaRole.BUTTON,
                        new Locator.GetByRoleOptions().setName("Intimate Discharge").setExact(false)).first().click();
                waitForAngularSettled();
                page.waitForTimeout(1_500);
            }
            return this;
        });
    }

    private void openDischargeSection() {
        // Prefer Case Sheet tabs (never sidebar links)
        Locator dischargeTab = page.getByLabel("Discharge", new Page.GetByLabelOptions().setExact(true)).first();
        if (dischargeTab.isVisible()) {
            dischargeTab.click();
            waitForAngularSettled();
            return;
        }
        Locator dischargePlanningTab = page.getByLabel("Discharge Planning", new Page.GetByLabelOptions().setExact(true)).first();
        if (dischargePlanningTab.isVisible()) {
            dischargePlanningTab.click();
            waitForAngularSettled();
            return;
        }
        Locator tabRole = page.locator("[role='tab']")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("^Discharge( Planning)?$")))
                .first();
        if (tabRole.isVisible()) {
            tabRole.click();
            waitForAngularSettled();
        }
    }

    private void initiateClinicalDischargeFromTabIfVisible(String dischargeType) {
        Locator initiateBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Initiate Clinical Discharge").setExact(true)).first();
        if (!initiateBtn.isVisible()) {
            return;
        }
        initiateBtn.click();
        waitForAngularSettled();

        Locator dialogRoot = page.locator(".p-dialog, [role='dialog']").first();
        dialogRoot.waitFor(new Locator.WaitForOptions().setTimeout(5_000));
        Locator dropdownTrigger = dialogRoot.locator("p-dropdown .p-dropdown-trigger, .p-dropdown-trigger").first();
        if (dropdownTrigger.isVisible()) {
            dropdownTrigger.click();
            waitForAngularSettled();
            page.locator(".p-dropdown-item, [role='option']")
                    .filter(new Locator.FilterOptions().setHasText(dischargeType != null ? dischargeType : "Discharge to Home"))
                    .first()
                    .click();
            waitForAngularSettled();
        }
        dialogRoot.getByRole(AriaRole.BUTTON,
                new Locator.GetByRoleOptions().setName("Initiate Clinical Discharge").setExact(false)).first().click();
        waitForAngularSettled();
        page.waitForTimeout(1_500);
    }

    /**
     * Intimates discharge (if not yet intimated), initiates clinical discharge if prompted,
     * and completes Order Reconciliation for all open schedules.
     */
    public ClinicalCaseSheetPage reconcileOrdersForDischarge() {
        return Allure.step("Intimate Discharge, Initiate Clinical Discharge, and Complete Order Reconciliation", () -> {
            intimateDischargeViaOtherActions("Discharge intimated by doctor");
            openDischargeSection();
            initiateClinicalDischargeFromTabIfVisible("Discharge to Home");

            Locator reconcileBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Mark Order Reconcillation").setExact(false)).first();
            reconcileBtn.click();
            waitForAngularSettled();

            Locator openSchedules = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Continue Open Schedule"));
            int count = openSchedules.count();
            for (int i = 0; i < count; i++) {
                Locator btn = openSchedules.nth(i);
                if (btn.isVisible()) {
                    btn.click();
                    waitForAngularSettled();
                }
            }
            if (reconcileBtn.isVisible()) {
                reconcileBtn.click();
                waitForAngularSettled();
            }
            return this;
        });
    }

    /**
     * Saves, completes, confirms, and signs off the Discharge Summary as Doctor.
     */
    public ClinicalCaseSheetPage completeAndSignOffDischargeSummary() {
        return Allure.step("Save, complete, and sign off Discharge Summary", () -> {
            Locator summaryTab = page.getByLabel("Discharge Summary").locator("a").first();
            if (!summaryTab.isVisible()) {
                openDischargeSection();
            }
            summaryTab.click();
            waitForAngularSettled();

            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Save as Draft")).click();
            waitForAngularSettled();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Mark as Completed")).click();
            waitForAngularSettled();
            page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Confirm").setExact(false)).first().click();
            waitForAngularSettled();
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Sign Off")).click();
            waitForAngularSettled();
            return this;
        });
    }

    /**
     * Intimates discharge and initiates clinical discharge from Nurse Discharge Planning tab.
     */
    public ClinicalCaseSheetPage intimateAndInitiateClinicalDischarge(String remarks, String dischargeType) {
        return Allure.step("Ensure Clinical Discharge is initiated as Nurse", () -> {
            openDischargeSection();
            initiateClinicalDischargeFromTabIfVisible(dischargeType);

            Locator reconcileBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Mark Order Reconcillation").setExact(false)).first();
            if (reconcileBtn.isVisible() && reconcileBtn.isEnabled()) {
                reconcileBtn.click();
                waitForAngularSettled();
            }
            return this;
        });
    }

    /**
     * Completes Department Clearance checkboxes and checklist items from Nurse Case Sheet.
     */
    public ClinicalCaseSheetPage completeDepartmentClearanceInUi(List<String> pendingDepartments,
                                                                 List<String> checklistLabels) {
        return Allure.step("Complete Nurse Department Clearance in UI", () -> {
            Locator deptClearanceLink = page.getByRole(AriaRole.LINK,
                    new Page.GetByRoleOptions().setName("Department Clearance").setExact(false)).first();
            if (!deptClearanceLink.isVisible()) {
                Locator clinicalDischargeTab = page.getByText("Clinical Discharge",
                        new Page.GetByTextOptions().setExact(true)).first();
                if (clinicalDischargeTab.isVisible()) {
                    clinicalDischargeTab.click();
                    waitForAngularSettled();
                }
            }
            if (!deptClearanceLink.isVisible()) {
                Locator moreTab = page.getByText("More", new Page.GetByTextOptions().setExact(false)).first();
                if (moreTab.isVisible()) {
                    moreTab.click();
                    waitForAngularSettled();
                }
            }
            if (deptClearanceLink.isVisible()) {
                deptClearanceLink.click();
                waitForAngularSettled();
            }

            for (String dept : pendingDepartments) {
                Locator row = page.getByRole(AriaRole.ROW)
                        .filter(new Locator.FilterOptions().setHasText(dept + " Pending"))
                        .first();
                if (row.isVisible()) {
                    row.locator("div").nth(3).click();
                }
            }

            for (String label : checklistLabels) {
                String jsSafeRegex = "^" + label.replaceAll("([.*+?^${}()|\\[\\]\\\\])", "\\\\$1") + "$";
                Locator item = page.locator("div")
                        .filter(new Locator.FilterOptions().setHasText(Pattern.compile(jsSafeRegex)))
                        .locator("div")
                        .nth(2);
                if (item.isVisible()) {
                    item.click();
                }
            }

            Locator markCompletedBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Mark as Completed")).first();
            if (markCompletedBtn.isVisible() && markCompletedBtn.isEnabled()) {
                markCompletedBtn.click();
                waitForAngularSettled();
            }

            Locator deptCompletedCb = page.locator("p-checkbox")
                    .filter(new Locator.FilterOptions().setHasText("Department Clearance Completed"))
                    .first();
            if (deptCompletedCb.isVisible()) {
                deptCompletedCb.click();
            }
            Locator updateStatusBtn = page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Update Status")).first();
            if (updateStatusBtn.isVisible() && updateStatusBtn.isEnabled()) {
                updateStatusBtn.click();
                waitForAngularSettled();
            }
            return this;
        });
    }

    /**
     * Completes Final Discharge Completion checklist, marks Bed Vacant, enters remarks,
     * and submits Final Discharge Completed as Doctor.
     */
    public ClinicalCaseSheetPage completeFinalDischargeInUi(String remarks) {
        return Allure.step("Complete Final Discharge Completion in UI (Bed Vacant + Submit)", () -> {
            openDischargeSection();
            Locator finalDischargeLink = page.getByRole(AriaRole.LINK,
                    new Page.GetByRoleOptions().setName("Final Discharge Completion").setExact(false)).first();
            if (!finalDischargeLink.isVisible()) {
                Locator finalDischargeText = page.getByText("Final Discharge Completion",
                        new Page.GetByTextOptions().setExact(false)).first();
                finalDischargeText.waitFor(new Locator.WaitForOptions().setTimeout(8_000));
                finalDischargeText.click();
            } else {
                finalDischargeLink.click();
            }
            waitForAngularSettled();

            // Select the first radio option ("Yes") for every checklist row
            Locator radioGroups = page.locator("p-radiobutton").locator("xpath=..");
            int groupCount = radioGroups.count();
            if (groupCount > 0) {
                for (int i = 0; i < groupCount; i++) {
                    Locator firstRadio = radioGroups.nth(i).locator(".p-radiobutton-box").first();
                    if (firstRadio.isVisible()) {
                        firstRadio.click();
                    }
                }
            } else {
                Locator boxes = page.locator(".p-radiobutton-box");
                int boxCount = boxes.count();
                for (int i = 0; i < boxCount; i += 2) {
                    if (boxes.nth(i).isVisible()) {
                        boxes.nth(i).click();
                    }
                }
            }
            waitForAngularSettled();

            // Select "Bed Vacant" from dropdown
            Locator bedDropdown = page.getByLabel("dropdown trigger").first();
            if (!bedDropdown.isVisible()) {
                bedDropdown = page.locator("p-dropdown .p-dropdown-trigger").first();
            }
            bedDropdown.click();
            waitForAngularSettled();
            page.locator(".p-dropdown-item, [role='option'], li")
                    .filter(new Locator.FilterOptions().setHasText("Bed Vacant"))
                    .first()
                    .click();
            waitForAngularSettled();

            Locator remarkInput = page.getByPlaceholder("Enter remark").first();
            if (remarkInput.isVisible()) {
                remarkInput.click();
                remarkInput.fill(remarks != null ? remarks : "Final discharge completed");
            }

            page.getByRole(AriaRole.BUTTON,
                    new Page.GetByRoleOptions().setName("Final Discharge Completed").setExact(false)).first().click();
            waitForAngularSettled();
            page.waitForTimeout(1_500);
            return this;
        });
    }
}
