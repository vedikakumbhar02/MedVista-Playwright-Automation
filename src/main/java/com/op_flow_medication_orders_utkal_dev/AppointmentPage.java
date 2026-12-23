package com.op_flow_medication_orders_utkal_dev;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.AriaRole;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AppointmentPage {

    private static final ZoneId APP_ZONE = ZoneId.of(System.getProperty("app.timezone", "Asia/Kolkata"));

    public String bookAndArriveAppointment(Page page, String doctorSearch, String doctorFullName, String uhid) {
        return bookAndArriveAppointment(page, doctorSearch, doctorFullName, uhid, 1);
    }

    public String bookAndArriveAppointment(Page page, String doctorSearch, String doctorFullName, String uhid, int doctorMatchIndex) {
        Locator appointmentMenu = page.locator("a").filter(new Locator.FilterOptions().setHasText(Pattern.compile("^Appointment$"))).first();
        if (!appointmentMenu.isVisible()) {
            AuthHelper.openModuleFromHome(page, "Front Desk Management");
        }
        appointmentMenu.waitFor();
        appointmentMenu.click();
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("New Appointment")).click();
        page.mouse().move(800, 300);

        page.locator("#SelectDoctors_empty").waitFor();
        page.locator("#SelectDoctors_empty").click();
        Locator physicianSearch = page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Search by Physician name"));
        physicianSearch.waitFor();
        page.locator(".p-dialog div:has(> .doc-right)").first().waitFor();
        physicianSearch.fill(doctorSearch);
        physicianSearch.press("Enter");
        page.waitForTimeout(1_500);

        String escapedDoctorName = doctorFullName.replaceAll("([\\\\.*+?^${}()|\\[\\]])", "\\\\$1");
        String escapedDoctorSearch = doctorSearch.replaceAll("([\\\\.*+?^${}()|\\[\\]])", "\\\\$1");
        Locator exactDoctorCards = page.locator(".p-dialog, [role='dialog']").locator("div:has(> .doc-right)")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile(escapedDoctorName, Pattern.CASE_INSENSITIVE)));
        Locator searchDoctorCards = page.locator(".p-dialog, [role='dialog']").locator("div:has(> .doc-right)")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile(escapedDoctorSearch, Pattern.CASE_INSENSITIVE)));
        Locator selectDoctorBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(Pattern.compile("Select doctor", Pattern.CASE_INSENSITIVE))).first();
        try {
            exactDoctorCards.first().waitFor(new Locator.WaitForOptions().setTimeout(5_000));
        } catch (TimeoutError ignored) {
            searchDoctorCards.first().or(selectDoctorBtn).first().waitFor();
        }

        Locator targetCards = exactDoctorCards.count() >= doctorMatchIndex ? exactDoctorCards : searchDoctorCards;
        int matchCount = targetCards.count();
        if (matchCount > 0) {
            int idx = Math.max(0, Math.min(doctorMatchIndex - 1, matchCount - 1));
            Locator chosenCard = targetCards.nth(idx);
            Locator cardSelectBtn = chosenCard
                    .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName(Pattern.compile("^Select$")))
                    .or(chosenCard.locator(".doc-right > .btn"))
                    .first();
            cardSelectBtn.scrollIntoViewIfNeeded();
            cardSelectBtn.click();
            System.out.println("      Selected doctor (" + (idx + 1) + "/" + matchCount + "): " + doctorFullName);
        } else {
            selectDoctorBtn.click();
            System.out.println("      Selected doctor: " + doctorFullName);
        }

        page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Enter at least 3 characters (")).fill(uhid);
        page.getByLabel("Search Patient").getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Search")).click();
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("SELECT")).click();

        String selectedSlot = selectTodayFutureSlot(page, doctorFullName);

        Locator bookBtn = page.locator(".p-dialog, [role='dialog']")
                .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Book Appointment"))
                .first();
        bookBtn.waitFor();
        page.waitForTimeout(800);
        bookBtn.click();

        Locator yesBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes"));
        Locator pendingBillingBtn = page.getByRole(AriaRole.ROW, new Page.GetByRoleOptions().setName(Pattern.compile("Billing\\*.*PENDING"))).getByRole(AriaRole.BUTTON);
        try {
            yesBtn.or(pendingBillingBtn).first().waitFor(new Locator.WaitForOptions().setTimeout(6_000));
        } catch (TimeoutError e) {
            if (bookBtn.isVisible()) {
                bookBtn.click();
            }
            yesBtn.or(pendingBillingBtn).first().waitFor();
        }
        if (yesBtn.isVisible()) {
            yesBtn.click();
        }
        System.out.println("      Appointment booked; opening consultation billing...");

        pendingBillingBtn.click();
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Commit & Print")).click();
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Yes")).click();
        System.out.println("      Consultation billed; returning focus to mark arrived...");

        page.waitForTimeout(1_500);
        page.bringToFront();

        Locator markArriveBtn = page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Mark Arrive"));
        markArriveBtn.waitFor();
        markArriveBtn.click();
        System.out.println("      Marked arrived; receipt generated. Holding 10 seconds before switching to Doctor...");
        page.waitForTimeout(10_000);

        return doctorFullName + " | " + LocalDate.now() + " | " + selectedSlot;
    }

    private String selectTodayFutureSlot(Page page, String doctorFullName) {
        String todayDate = LocalDate.now(APP_ZONE)
                .format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH));
        LocalTime now = LocalTime.now(APP_ZONE);

        // Wait for calendar appointments to render for today
        Locator todayAppointments = page.locator(".e-appointment[aria-label*='" + todayDate + "']")
                .or(page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions()
                        .setName(Pattern.compile("Begin From.*" + todayDate.replaceAll("([\\\\.*+?^${}()|\\[\\]])", "\\\\$1"), Pattern.CASE_INSENSITIVE))));
        todayAppointments.first().waitFor(new Locator.WaitForOptions().setTimeout(30_000));

        // Do not use \bOpen\b against textContent because spans concatenate as "Open9:10 PM" (no word boundary between 'n' and '9')
        Locator todayOpenSlots = page.locator(".e-appointment[aria-label*='Begin From'][aria-label*='" + todayDate + "']")
                .filter(new Locator.FilterOptions().setHasText(Pattern.compile("Open", Pattern.CASE_INSENSITIVE)));

        long deadline = System.currentTimeMillis() + 15_000;
        while (todayOpenSlots.count() == 0 && System.currentTimeMillis() < deadline) {
            page.waitForTimeout(500);
        }

        if (todayOpenSlots.count() == 0) {
            throw new IllegalStateException("BLOCKER: No Open slots found today (" + todayDate + ") for " + doctorFullName);
        }

        List<Integer> upcomingIndices = findFutureSlotIndices(
                todayOpenSlots,
                now,
                Pattern.compile("Begin From.*?at\\s+(\\d{1,2}:\\d{2}(?::\\d{2})?\\s*[AP]M)", Pattern.CASE_INSENSITIVE)
        );
        if (upcomingIndices.isEmpty()) {
            throw new IllegalStateException("BLOCKER: No upcoming open slots available today (" + todayDate + ") after " + now + " for " + doctorFullName);
        }

        Locator bookBtn = page.locator(".p-dialog, [role='dialog']")
                .getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Book Appointment"))
                .first();

        for (int attempt = 0; attempt < Math.min(5, upcomingIndices.size()); attempt++) {
            int pickPos = ThreadLocalRandom.current().nextInt(upcomingIndices.size());
            int chosenSlotIdx = upcomingIndices.remove(pickPos);
            Locator chosenSlot = todayOpenSlots.nth(chosenSlotIdx);
            String label = readSlotText(chosenSlot);
            System.out.println("      Selected today's future Open slot (" + (chosenSlotIdx + 1) + "/" + todayOpenSlots.count() + "): " + label);
            chosenSlot.scrollIntoViewIfNeeded();
            chosenSlot.click();
            try {
                bookBtn.waitFor(new Locator.WaitForOptions().setTimeout(6_000));
                return label;
            } catch (TimeoutError ignored) {
                System.out.println("      Slot did not open Book Appointment; trying another upcoming slot...");
            }
        }
        bookBtn.waitFor();
        return "Today's Open Slot";
    }

    private List<Integer> findFutureSlotIndices(Locator slots, LocalTime now, Pattern timePattern) {
        List<Integer> indices = new ArrayList<>();
        int count = slots.count();
        DateTimeFormatter fmtWithSec = DateTimeFormatter.ofPattern("h:mm:ss a", Locale.ENGLISH);
        DateTimeFormatter fmtNoSec = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

        for (int i = 0; i < count; i++) {
            Locator slot = slots.nth(i);
            String aria = slot.getAttribute("aria-label");
            String text = slot.innerText();
            if (text != null && (text.toLowerCase(Locale.ENGLISH).contains("elapsed") || !text.toLowerCase(Locale.ENGLISH).contains("open"))) {
                continue;
            }
            String source = (aria != null && !aria.isBlank()) ? aria : text;
            if (source == null || source.isBlank()) {
                continue;
            }
            Matcher m = timePattern.matcher(source);
            if (!m.find()) {
                m = Pattern.compile("(\\d{1,2}:\\d{2}(?::\\d{2})?\\s*[AP]M)", Pattern.CASE_INSENSITIVE).matcher(source);
                if (!m.find()) {
                    continue;
                }
            }
            String rawTime = m.group(1).trim().replaceAll("\\s+", " ").toUpperCase(Locale.ENGLISH);
            try {
                LocalTime slotTime = rawTime.split(":").length == 3
                        ? LocalTime.parse(rawTime, fmtWithSec)
                        : LocalTime.parse(rawTime, fmtNoSec);
                if (slotTime.isAfter(now)) {
                    indices.add(i);
                }
            } catch (Exception ignored) {
            }
        }
        return indices;
    }

    private String readSlotText(Locator slot) {
        String label = slot.getAttribute("aria-label");
        if (label == null || label.isBlank()) {
            label = slot.innerText();
        }
        if (label == null || label.isBlank()) {
            label = slot.getAttribute("title");
        }
        return label;
    }
}
