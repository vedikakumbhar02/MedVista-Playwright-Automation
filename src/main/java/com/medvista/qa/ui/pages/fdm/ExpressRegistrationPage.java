package com.medvista.qa.ui.pages.fdm;

import com.medvista.qa.api.models.PatientRecord;
import com.medvista.qa.ui.base.BasePage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import io.qameta.allure.Allure;

/**
 * Front Desk Express Registration page (#/front-desk-management/patient/quick-registration).
 */
public class ExpressRegistrationPage extends BasePage {

    private final Locator heading;
    private final Locator firstNameInput;
    private final Locator lastNameInput;
    private final Locator mobileInput;
    private final Locator dobInput;
    private final Locator registerBtn;
    private final Locator clearBtn;

    public ExpressRegistrationPage(Page page) {
        super(page);
        this.heading = page.locator(".layout-content, .layout-main, main").getByText("Quick Registration",
                new Locator.GetByTextOptions().setExact(false)).first();
        this.firstNameInput = page.getByPlaceholder("Enter First Name", new Page.GetByPlaceholderOptions().setExact(false)).first();
        this.lastNameInput = page.getByPlaceholder("Enter Last Name", new Page.GetByPlaceholderOptions().setExact(false)).first();
        this.mobileInput = page.locator("input[placeholder='Mobile']").first();
        this.dobInput = page.locator("p-calendar#dob input, input[placeholder='DD/MM/YYYY']").first();
        this.registerBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Register").setExact(false));
        this.clearBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Clear").setExact(false));
    }

    public ExpressRegistrationPage open() {
        navigateToRoute("expressRegistration");
        registerBtn.waitFor(new Locator.WaitForOptions().setState(com.microsoft.playwright.options.WaitForSelectorState.VISIBLE));
        // Allow master data (e.g. countries / nationality) hydration to settle before interacting
        page.waitForLoadState(com.microsoft.playwright.options.LoadState.NETWORKIDLE);
        return this;
    }

    public boolean isLoaded() {
        return heading.isVisible() && registerBtn.isVisible();
    }

    public Response registerQuickPatient(PatientRecord patient) {
        return Allure.step("Quick register synthetic patient: " + patient.getFullName(), () -> {
            String salutationOption = patient.getSalutation().endsWith(".")
                    ? patient.getSalutation()
                    : patient.getSalutation() + ".";
            String selectedSalutation = dropdown().selectByLabelWithFallback(
                    "Salutation", salutationOption, patient.getSalutation(), "Mr.", "Mr");
            if (!selectedSalutation.isBlank()) {
                patient.setSalutation(selectedSalutation.replace(".", ""));
            }
            firstNameInput.fill(patient.getFirstName());
            if (lastNameInput.count() > 0) {
                lastNameInput.fill(patient.getLastName());
            }
            if (dobInput.count() > 0) {
                dobInput.fill(patient.getDobDisplay());
                dobInput.press("Escape");
                dobInput.press("Tab");
            }
            String genderOption = "M".equalsIgnoreCase(patient.getGender()) ? "Male" : "Female";
            String selectedGender = dropdown().selectByLabelWithFallback(
                    "Gender", genderOption, patient.getGender(), "Male");
            if (selectedGender.toLowerCase().startsWith("f")) {
                patient.setGender("F");
            } else if (selectedGender.toLowerCase().startsWith("m")) {
                patient.setGender("M");
            }
            if (mobileInput.count() > 0) {
                mobileInput.fill(patient.getMobile());
                mobileInput.press("Tab");
            }
            Response res = runAndWaitForApi("/core/patient/op/quick/register", () -> {
                registerBtn.click();
                Locator continueBtn = page.getByRole(AriaRole.BUTTON,
                        new Page.GetByRoleOptions().setName("Continue With New Registration").setExact(false)).first();
                try {
                    continueBtn.waitFor(new Locator.WaitForOptions().setTimeout(3_000));
                    if (continueBtn.isVisible()) {
                        continueBtn.click();
                    }
                } catch (Exception ignored) {
                    // No duplicate-match modal shown; registration proceeds directly.
                }
            });
            waitForAngularSettled();
            return res;
        });
    }

    public void clearForm() {
        clearBtn.click();
    }
}
