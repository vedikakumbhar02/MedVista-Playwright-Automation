package com.op_flow_medication_orders_utkal_dev;

import com.medvista.qa.opflow.OpFlowUiFallbacks;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.AriaRole;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PatientRegistrationPage {

    private static final List<String> FIRST_NAMES = List.of(
            "Aarav", "Rohan", "Vikram", "Kabir", "Siddharth",
            "Arjun", "Karthik", "Nikhil", "Rahul", "Aditya"
    );
    private static final List<String> LAST_NAMES = List.of(
            "Sharma", "Patel", "Verma", "Reddy", "Nair",
            "Singh", "Gupta", "Joshi", "Kulkarni", "Das"
    );

    public static class PatientData {
        public final String title;
        public final String firstName;
        public final String lastName;
        public final String age;
        public final String mobile;
        public final String gender;
        public final String email;
        public String uhid;

        public PatientData(String firstName, String lastName, String age, String mobile) {
            this("Mr.", firstName, lastName, age, mobile, "Male", "");
        }

        public PatientData(String title, String firstName, String lastName, String age, String mobile, String gender, String email) {
            this.title = (title == null || title.isBlank()) ? "Mr." : title;
            this.firstName = firstName;
            this.lastName = lastName;
            this.age = age;
            this.mobile = mobile;
            this.gender = (gender == null || gender.isBlank()) ? "Male" : gender;
            this.email = email == null ? "" : email;
        }
    }

    public static String generateRandomMobile() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        StringBuilder mobileBuilder = new StringBuilder("92");
        for (int i = 0; i < 8; i++) {
            mobileBuilder.append(rng.nextInt(9));
        }
        return mobileBuilder.toString();
    }

    public static PatientData generateRandomPatient() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String runTag = LocalDateTime.now().format(DateTimeFormatter.ofPattern("mmss"));
        String firstName = FIRST_NAMES.get(rng.nextInt(FIRST_NAMES.size())) + runTag;
        String lastName = LAST_NAMES.get(rng.nextInt(LAST_NAMES.size())) + rng.nextInt(10, 99);
        String age = String.valueOf(rng.nextInt(20, 65));
        return new PatientData(firstName, lastName, age, generateRandomMobile());
    }

    public String registerPatient(Page page, PatientData patient) {
        AuthHelper.openModuleFromHome(page, "Front Desk Management");

        Locator firstNameInput = page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Enter First Name"));
        firstNameInput.waitFor();

        page.locator(".p-dropdown-trigger").first().click();
        page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(patient.title)).click();

        firstNameInput.fill(patient.firstName);
        page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Enter Last Name")).fill(patient.lastName);

        // Check Estimated Age first, then enter Age
        page.locator("p-checkbox").filter(new Locator.FilterOptions().setHasText("Estimated Age")).locator("div").nth(2).click();
        Locator ageInput = page.getByRole(AriaRole.SPINBUTTON, new Page.GetByRoleOptions().setName("Enter Age"));
        ageInput.waitFor();
        ageInput.click();
        ageInput.fill(patient.age);

        Locator mobileInput = page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Mobile").setExact(true));
        mobileInput.fill(patient.mobile);
        if (!patient.email.isBlank()) {
            Locator emailInput = page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Enter Email"));
            if (emailInput.count() > 0 && emailInput.isVisible()) {
                emailInput.fill(patient.email);
            }
        }
        selectGender(page, patient.gender);
        page.waitForTimeout(2_000);

        AtomicReference<String> apiMpi = new AtomicReference<>();
        Consumer<Response> regListener = res -> {
            if (res.url().contains("/core/patient/op/quick/register") && res.status() == 200) {
                try {
                    Matcher mpiMatcher = Pattern.compile("\"mpi\"\\s*:\\s*\"(\\d+)\"").matcher(res.text());
                    if (mpiMatcher.find()) {
                        apiMpi.set(mpiMatcher.group(1));
                    }
                } catch (Exception ignored) {
                }
            }
        };
        page.onResponse(regListener);

        try {
            Locator registerBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Register")));
            Locator continueWithNewBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Continue With New")));
            Locator uhidRow = page.locator("tr").filter(new Locator.FilterOptions().setHasText("UHID:")).first();
            Locator successToast = page.locator(".p-toast-message").filter(new Locator.FilterOptions().setHasText("Patient Added Successfully")).first();
            Locator invalidMobileError = page.locator(".p-toast-message-error, .p-toast-detail")
                    .filter(new Locator.FilterOptions().setHasText(Pattern.compile("invalid|mobile|already|exists", Pattern.CASE_INSENSITIVE)))
                    .first();

            for (int attempt = 1; attempt <= 3; attempt++) {
                registerBtn.click();
                try {
                    continueWithNewBtn.or(uhidRow).or(successToast).or(invalidMobileError).first()
                            .waitFor(new Locator.WaitForOptions().setTimeout(15_000));
                } catch (com.microsoft.playwright.TimeoutError ignored) {
                }

                if (apiMpi.get() != null || continueWithNewBtn.isVisible() || uhidRow.isVisible() || successToast.isVisible()) {
                    break;
                }

                if (attempt < 3) {
                    String newMobile = generateRandomMobile();
                    System.out.println("      Mobile validation/registration did not complete; retrying with new mobile: " + newMobile);
                    mobileInput.click();
                    mobileInput.fill("");
                    mobileInput.fill(newMobile);
                    page.waitForTimeout(2_000);
                }
            }

            if (continueWithNewBtn.isVisible()) {
                continueWithNewBtn.click();
            }

            if (uhidRow.count() > 0 && uhidRow.isVisible()) {
                String rowText = uhidRow.innerText();
                Matcher matcher = Pattern.compile("\\b(\\d{6,})\\b").matcher(rowText);
                if (matcher.find()) {
                    patient.uhid = matcher.group(1);
                    return patient.uhid;
                }
            }

            if (apiMpi.get() != null) {
                patient.uhid = apiMpi.get();
                return patient.uhid;
            }

            uhidRow.waitFor();
            String rowText = uhidRow.innerText();
            Matcher matcher = Pattern.compile("\\b(\\d{6,})\\b").matcher(rowText);
            if (!matcher.find()) {
                throw new IllegalStateException("Could not extract UHID from row text: " + rowText);
            }
            patient.uhid = matcher.group(1);
            return patient.uhid;
        } finally {
            page.offResponse(regListener);
        }
    }

    private void selectGender(Page page, String gender) {
        Locator selectGenPlaceholder = page.getByText(Pattern.compile("Select Gen", Pattern.CASE_INSENSITIVE)).first();
        if (selectGenPlaceholder.count() == 0 || !selectGenPlaceholder.isVisible()) {
            return;
        }
        selectGenPlaceholder.click();
        OpFlowUiFallbacks.selectVisibleOptionWithFallback(page, gender, "Patient Gender");
    }
}
