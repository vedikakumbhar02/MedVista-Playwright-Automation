package com.medvista.qa.ui.pages.adt;

import com.medvista.qa.api.models.BedInfo;
import com.medvista.qa.config.IpFlowConfig;
import com.medvista.qa.ui.base.BasePage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

/**
 * New IP Admission &amp; Bed Allotment form (#/adt/admission/new-admission).
 */
public class NewIpAdmissionPage extends BasePage {

    private final Locator admitPatientBtn;
    private final Locator admitPatientAndExitBtn;
    private final Locator resetBtn;
    private String selectedDepartment;
    private String selectedBedCategory;
    private String selectedPayerDisplay;
    private String selectedPhysician;

    public NewIpAdmissionPage(Page page) {
        super(page);
        this.admitPatientBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Admit Patient").setExact(true));
        this.admitPatientAndExitBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Admit Patient and Exit").setExact(true));
        this.resetBtn = page.getByRole(AriaRole.BUTTON,
                new Page.GetByRoleOptions().setName("Reset").setExact(true));
    }

    public boolean isLoaded() {
        return admitPatientBtn.isVisible() || admitPatientAndExitBtn.isVisible();
    }

    public String getSelectedDepartment() {
        return selectedDepartment;
    }

    public String getSelectedBedCategory() {
        return selectedBedCategory;
    }

    public String getSelectedPayerDisplay() {
        return selectedPayerDisplay;
    }

    public String getSelectedPhysician() {
        return selectedPhysician;
    }

    public NewIpAdmissionPage selectCareSettingAndDepartment(String careSetting, String department,
                                                             String billingBedCategory, String payerType) {
        return Allure.step("Fill Admission section (Care Setting, Department, Bed Category, Payer)", () -> {
            sidebar().ensureCollapsedAndMovePointerClear();
            String currentCare = dropdown().getSelectedTextByLabel("Care Setting");
            if (!currentCare.equalsIgnoreCase(careSetting)) {
                try {
                    runAndWaitForApi("/ipd/bed/category",
                            () -> dropdown().selectByLabelWithFallback("Care Setting", careSetting, "IP", "Inpatient"));
                } catch (Exception e) {
                    log.warn("Care Setting fallback selection did not trigger /ipd/bed/category: {}", e.getMessage());
                }
            }
            this.selectedDepartment = dropdown().selectByLabelWithFallback("Department", department);

            IpFlowConfig flowCfg = IpFlowConfig.load();
            String categoryToSelect = (billingBedCategory != null && !billingBedCategory.isEmpty())
                    ? billingBedCategory
                    : flowCfg.getPreferredBedCategory();
            Locator bedCategoryDropdown = page.locator("#bedSiteMasterAss:visible");
            if (bedCategoryDropdown.count() > 0) {
                this.selectedBedCategory = dropdown().selectByTriggerWithFallback(
                        bedCategoryDropdown.first(), categoryToSelect, flowCfg.getPreferredBedCategory());
            } else {
                this.selectedBedCategory = dropdown().selectByLabelWithFallback(
                        "Billing Bed Category", categoryToSelect, flowCfg.getPreferredBedCategory());
            }

            String payerOption = (payerType == null || payerType.isEmpty()
                    || flowCfg.getPayerType().equalsIgnoreCase(payerType))
                    ? flowCfg.getPayerDisplayFallback()
                    : payerType;
            String currentPayer = dropdown().getSelectedTextByLabel("Payer Type");
            if (!currentPayer.toLowerCase().contains(payerOption.toLowerCase())) {
                boolean isInsurance = payerOption.toLowerCase().contains("ins");
                if (isInsurance) {
                    this.selectedPayerDisplay = dropdown().selectByLabelWithFallback(
                            "Payer Type", payerOption, "Insurance", "Ins");
                } else {
                    this.selectedPayerDisplay = dropdown().selectByLabelWithFallback(
                            "Payer Type", payerOption, "Selfpay", "Self Pay", "SP", "Cash");
                }
            } else {
                this.selectedPayerDisplay = currentPayer;
            }
            waitForAngularSettled();
            return this;
        });
    }

    public NewIpAdmissionPage selectBedAllotment(BedInfo bed) {
        return Allure.step("Allot Bed: " + bed.getWardName() + " / " + bed.getBedName(), () -> {
            String defaultWard = IpFlowConfig.load().getPreferredWard();
            String preferredWard = (bed.getWardName() != null && !bed.getWardName().isEmpty())
                    ? bed.getWardName()
                    : defaultWard;
            boolean allotted = trySelectWardRoomBed(preferredWard, bed.getRoomName(), bed.getBedName());
            if (!allotted && defaultWard != null && !defaultWard.equalsIgnoreCase(preferredWard)) {
                allotted = trySelectWardRoomBed(defaultWard, null, null);
            }
            if (!allotted) {
                // Dynamically discover all live wards in the dropdown and pick the first one with an available bed
                java.util.List<String> liveWards = dropdown().getOptionsByLabel("Ward");
                for (String candidateWard : liveWards) {
                    if (candidateWard.equalsIgnoreCase(preferredWard) || candidateWard.equalsIgnoreCase(defaultWard)) {
                        continue;
                    }
                    if (trySelectWardRoomBed(candidateWard, null, null)) {
                        allotted = true;
                        break;
                    }
                }
            }
            if (!allotted) {
                throw new IllegalStateException("No eligible vacant bed available in any live Ward in Bed Allotment dropdown.");
            }
            bed.setWardName(dropdown().getSelectedTextByLabel("Ward"));
            bed.setRoomName(dropdown().getSelectedTextByLabel("Select Room"));
            bed.setBedName(dropdown().getSelectedTextByLabel("Bed"));
            if (this.selectedBedCategory != null && !this.selectedBedCategory.isBlank()) {
                bed.setBedCategoryName(this.selectedBedCategory);
            }
            return this;
        });
    }

    private boolean trySelectWardRoomBed(String wardName, String preferredRoom, String preferredBed) {
        try {
            final boolean[] wardMatched = {false};
            runAndWaitForApi("/ipd/room/details/by/ward",
                    () -> wardMatched[0] = dropdown().trySelectByLabel("Ward", wardName, 3_500));
            if (!wardMatched[0]) {
                return false;
            }
        } catch (Exception e) {
            log.warn("Unable to select ward '{}': {}", wardName, e.getMessage());
            return false;
        }

        boolean roomSelected = false;
        if (preferredRoom != null && !preferredRoom.isEmpty()) {
            try {
                final boolean[] matched = {false};
                runAndWaitForApi("/ipd/bed/details/by/room",
                        () -> matched[0] = dropdown().trySelectByLabel("Select Room", preferredRoom, 3_000));
                roomSelected = matched[0];
            } catch (Exception ignored) {
                roomSelected = false;
            }
        }
        if (!roomSelected) {
            try {
                final boolean[] selectedFirst = {false};
                runAndWaitForApi("/ipd/bed/details/by/room",
                        () -> selectedFirst[0] = dropdown().selectFirstOptionByLabel("Select Room"));
                roomSelected = selectedFirst[0];
            } catch (Exception ignored) {
                return false;
            }
        }
        if (!roomSelected) {
            return false;
        }

        if (preferredBed != null && !preferredBed.isEmpty()
                && dropdown().trySelectByLabel("Bed", preferredBed, 3_000)) {
            return true;
        }
        return dropdown().selectFirstOptionByLabel("Bed");
    }

    public NewIpAdmissionPage assignAdmittingPhysician(String physicianSearchQuery, String physicianOptionName) {
        return Allure.step("Assign Admitting Physician (preferred: " + physicianOptionName + ")", () -> {
            Locator physicianSection = page.locator("form:visible, div.card:visible, div:visible")
                    .filter(new Locator.FilterOptions().setHasText("Physician Team"))
                    .filter(new Locator.FilterOptions().setHasNotText("Additional Care Team"))
                    .filter(new Locator.FilterOptions().setHas(page.locator("p-autocomplete, p-dropdown, [role='combobox']")))
                    .last();
            if (physicianSection.count() == 0) {
                physicianSection = page.locator("div:visible")
                        .filter(new Locator.FilterOptions().setHasText("Physician Team"))
                        .filter(new Locator.FilterOptions().setHas(page.locator("p-autocomplete, p-dropdown, [role='combobox']")))
                        .last();
            }
            Locator autoInput = physicianSection.locator("p-autocomplete input");
            if (autoInput.count() > 0 && autoInput.first().isVisible()) {
                this.selectedPhysician = dropdown().selectAutocompleteWithFallback(
                        autoInput.first(), physicianSearchQuery, physicianOptionName);
            } else {
                Locator physicianLabel = physicianSection.locator("label:visible")
                        .filter(new Locator.FilterOptions().setHasText("Physician"));
                Locator physicianContainer = physicianSection.locator("div:visible")
                        .filter(new Locator.FilterOptions().setHas(physicianLabel))
                        .filter(new Locator.FilterOptions().setHas(page.locator(".p-dropdown:visible, [role='combobox']:visible")))
                        .last();
                this.selectedPhysician = dropdown().selectByTriggerWithFallback(
                        physicianContainer, physicianOptionName, physicianSearchQuery);
            }
            Locator addBtn = physicianSection.getByRole(AriaRole.BUTTON,
                    new Locator.GetByRoleOptions().setName("Add").setExact(false)).first();
            addBtn.click();
            waitForAngularSettled();
            return this;
        });
    }

    public Response submitAdmissionAndExit() {
        return Allure.step("Submit IP Admission and Exit", () -> {
            Response res = runAndWaitForApi("/ipd/ip/admit/patient", admitPatientAndExitBtn::click);
            waitForAngularSettled();
            return res;
        });
    }

    public void resetForm() {
        resetBtn.click();
    }
}
