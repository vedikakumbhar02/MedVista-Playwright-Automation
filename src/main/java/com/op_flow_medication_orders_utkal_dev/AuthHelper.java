package com.op_flow_medication_orders_utkal_dev;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.WaitForSelectorState;
import com.microsoft.playwright.options.WaitUntilState;
import java.util.List;
import java.util.regex.Pattern;

public class AuthHelper {

    public static void login(Page page, String username, String password) {
        Locator userBox = page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Username *"));
        userBox.waitFor();
        userBox.fill(username);
        page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Password *")).fill(password);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Sign In", Pattern.CASE_INSENSITIVE))).first().click();
    }

    public static void logout(Page page, String profileDisplayName) {
        closePopupTabs(page);
        dismissModalOverlay(page);
        Locator profileTrigger = page.getByText(
                Pattern.compile(profileDisplayName.replace(".", "\\."), Pattern.CASE_INSENSITIVE)
        ).first();
        profileTrigger.waitFor();
        profileTrigger.click();
        page.locator(".flex > button:nth-child(5)").click();
    }

    /**
     * Opens a fresh tab at the login URL after clearing session/cookies, brings it
     * to the front, and returns it so the next user can log in cleanly even when
     * a receipt/PDF tab was opened by the previous step.
     */
    public static Page openLoginTab(Page currentPage, String loginUrl, double defaultTimeoutMs, double navTimeoutMs) {
        currentPage.waitForTimeout(1_500);
        try {
            currentPage.context().clearCookies();
        } catch (Exception ignored) {
        }
        Page freshTab = currentPage.context().newPage();
        freshTab.setDefaultTimeout(defaultTimeoutMs);
        freshTab.setDefaultNavigationTimeout(navTimeoutMs);
        freshTab.navigate(loginUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        try {
            freshTab.evaluate("() => { localStorage.clear(); sessionStorage.clear(); }");
            freshTab.navigate(loginUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        } catch (Exception ignored) {
        }
        freshTab.bringToFront();
        freshTab.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Username *")).waitFor();
        return freshTab;
    }

    /**
     * Closes any receipt/print popup tabs, clears session/cookies so the previous user
     * is logged out, and navigates directly back to the login URL.
     */
    public static void navigateToLoginPage(Page mainPage, String loginUrl) {
        closePopupTabs(mainPage);
        try {
            mainPage.context().clearCookies();
            mainPage.evaluate("() => { try { localStorage.clear(); sessionStorage.clear(); } catch (e) {} }");
        } catch (Exception ignored) {
            // Ignore if current page is a PDF or non-app origin
        }
        mainPage.navigate(loginUrl, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED));
        mainPage.bringToFront();
        mainPage.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Username *")).waitFor();
    }

    /**
     * Closes any receipt/print popup tabs, returns to the application URL if the main tab
     * navigated to a receipt/PDF, and brings the main application tab to the front.
     * Does NOT close in-page modal dialogs.
     */
    public static void closePopupTabs(Page mainPage) {
        mainPage.waitForTimeout(1_500);
        List<Page> pages = mainPage.context().pages();
        for (Page p : pages) {
            if (!p.equals(mainPage) && !p.isClosed()) {
                p.close();
            }
        }
        if (!mainPage.url().contains("medvistaglobal.com")) {
            mainPage.goBack();
        }
        mainPage.bringToFront();
    }

    /**
     * Dismisses any leftover PrimeNG modal overlay so header controls are clickable.
     */
    public static void dismissModalOverlay(Page mainPage) {
        Locator dialogMask = mainPage.locator(".p-dialog-mask").first();
        if (dialogMask.count() > 0 && dialogMask.isVisible()) {
            Locator closeBtn = mainPage.locator(
                    ".p-dialog-header-close, .p-dialog button:has-text('Close'), " +
                    ".p-dialog button:has-text('Ok'), .p-dialog button:has-text('OK')"
            ).first();
            if (closeBtn.count() > 0 && closeBtn.isVisible()) {
                closeBtn.click();
            } else {
                mainPage.keyboard().press("Escape");
            }
            try {
                dialogMask.waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN).setTimeout(5_000));
            } catch (Exception ignored) {
                // Proceed if overlay was already detached
            }
        }
    }

    /**
     * Navigates to the given module (e.g. "Front Desk Management", "Outpatient Consultation", "Pharmacy")
     * from the current page or via the MedVista Home dashboard, expanding "Show more" only if needed.
     */
    public static void openModuleFromHome(Page page, String moduleName) {
        closePopupTabs(page);
        dismissModalOverlay(page);

        Pattern modulePattern = Pattern.compile("^\\s*" + moduleName + "\\s*$", Pattern.CASE_INSENSITIVE);
        Locator moduleTile = page.locator("label")
                .filter(new Locator.FilterOptions().setHasText(modulePattern))
                .or(page.locator(".card").filter(new Locator.FilterOptions().setHasText(Pattern.compile("\\b" + moduleName + "\\b", Pattern.CASE_INSENSITIVE))))
                .first();

        if (!moduleTile.isVisible()) {
            Locator homeLink = page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("MedVista")).first();
            if (homeLink.count() > 0 && homeLink.isVisible()) {
                homeLink.click();
                page.waitForTimeout(1_000);
            }
        }

        Locator showMoreBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Show more", Pattern.CASE_INSENSITIVE))).first();
        moduleTile.or(showMoreBtn).first().waitFor();
        if (!moduleTile.isVisible() && showMoreBtn.isVisible()) {
            showMoreBtn.click();
            page.waitForTimeout(800);
        }
        moduleTile.waitFor();
        moduleTile.scrollIntoViewIfNeeded();
        moduleTile.click();
    }
}
