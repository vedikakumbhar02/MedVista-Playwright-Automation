package com.medvista.qa.ui.pages.auth;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.security.CredentialProvider;
import com.medvista.qa.ui.base.BasePage;
import com.medvista.qa.ui.pages.home.HomeLauncherPage;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.WaitForSelectorState;
import io.qameta.allure.Allure;

/**
 * Page Object for MedVista / VistaMax Login screen (#/auth/login).
 * Locators verified against live Angular 17 + PrimeNG DOM.
 */
public class LoginPage extends BasePage {

    private final Locator usernameInput;
    private final Locator passwordInput;
    private final Locator passwordToggleBtn;
    private final Locator rememberMeCheckbox;
    private final Locator forgotPasswordBtn;
    private final Locator signInBtn;
    private final Locator formError;
    private final Locator brandTitle;

    public LoginPage(Page page) {
        super(page);
        this.usernameInput = page.locator("input#username[formcontrolname='username']");
        this.passwordInput = page.locator("input#password[formcontrolname='password']");
        this.passwordToggleBtn = page.locator("button.eye-btn[type='button']");
        this.rememberMeCheckbox = page.locator("label.remember input[type='checkbox']");
        this.forgotPasswordBtn = page.locator("button.forgot[type='button']");
        this.signInBtn = page.locator("button.sign-in[type='submit']");
        this.formError = page.locator("form div.form-error");
        this.brandTitle = page.locator("h1.brand");
    }

    public LoginPage open() {
        navigateToRoute("login");
        usernameInput.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        return this;
    }

    public boolean isLoaded() {
        return usernameInput.isVisible() && passwordInput.isVisible() && signInBtn.isVisible();
    }

    public String brandHeading() {
        return brandTitle.innerText().trim();
    }

    public HomeLauncherPage loginAs(UserRole role) {
        CredentialProvider.Credentials creds = CredentialProvider.getRequired(role);
        return Allure.step("Sign in as " + role.getDisplayName() + " (" + creds.getUsername() + ")",
                () -> loginExpectingSuccess(creds.getUsername(), creds.getPassword()));
    }

    public HomeLauncherPage loginExpectingSuccess(String username, String password) {
        submitCredentials(username, password);
        waitForRouteHash("/#/home");
        return new HomeLauncherPage(page);
    }

    public LoginPage loginExpectingFailure(String username, String password) {
        Response response = runAndWaitForApi("/ltauth/login", () -> {
            usernameInput.fill(username);
            passwordInput.fill(password);
            signInBtn.click();
        });
        log.info("Negative login attempt returned HTTP {}", response.status());
        formError.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        return this;
    }

    public void submitCredentials(String username, String password) {
        Response loginResponse = runAndWaitForApi("/ltauth/login", () -> {
            usernameInput.fill(username);
            passwordInput.fill(password);
            signInBtn.click();
        });
        if (loginResponse.status() >= 400) {
            String err = formError.isVisible() ? formError.innerText().trim() : "HTTP " + loginResponse.status();
            throw new IllegalStateException("Login failed for user '" + username + "': " + err);
        }
    }

    public String getErrorMessage() {
        formError.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE));
        return formError.innerText().trim();
    }

    public void togglePasswordVisibility() {
        passwordToggleBtn.click();
    }

    public String passwordInputType() {
        return passwordInput.getAttribute("type");
    }

    public boolean isForgotPasswordVisible() {
        return forgotPasswordBtn.isVisible();
    }

    public boolean isRememberMeVisible() {
        return rememberMeCheckbox.isVisible();
    }
}
