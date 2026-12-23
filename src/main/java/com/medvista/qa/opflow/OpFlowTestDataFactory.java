package com.medvista.qa.opflow;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Generates collision-free synthetic patient profiles using OP Flow dataset defaults.
 */
public final class OpFlowTestDataFactory {

    public static final class PatientProfile {
        public final String title;
        public final String firstName;
        public final String lastName;
        public final String age;
        public final String mobile;
        public final String gender;
        public final String email;

        public PatientProfile(String title, String firstName, String lastName,
                              String age, String mobile, String gender, String email) {
            this.title = title;
            this.firstName = firstName;
            this.lastName = lastName;
            this.age = age;
            this.mobile = mobile;
            this.gender = gender;
            this.email = email;
        }

        public String fullName() {
            return firstName + " " + lastName;
        }

        public String maskedSummary() {
            return maskWord(firstName) + " " + maskWord(lastName)
                    + " (Age: " + age + ", Gender: " + gender + ", Mobile: " + maskPhone(mobile) + ")";
        }

        private static String maskWord(String v) {
            if (v == null || v.length() <= 2) {
                return "***";
            }
            return v.substring(0, 2) + "***";
        }

        private static String maskPhone(String m) {
            if (m == null || m.length() < 4) {
                return "******";
            }
            return m.substring(0, 2) + "******" + m.substring(m.length() - 2);
        }
    }

    private OpFlowTestDataFactory() {
    }

    public static PatientProfile generateUniquePatient(
            String title,
            String gender,
            int minAge,
            int maxAge,
            String mobilePrefix,
            String emailDomain,
            List<String> firstNames,
            List<String> lastNames) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String tag = LocalDateTime.now().format(DateTimeFormatter.ofPattern("mmss"));
        String fn = firstNames.get(rng.nextInt(firstNames.size())) + tag;
        String ln = lastNames.get(rng.nextInt(lastNames.size())) + rng.nextInt(10, 99);
        int age = rng.nextInt(minAge, Math.max(minAge + 1, maxAge + 1));

        String prefix = (mobilePrefix == null || mobilePrefix.isEmpty()) ? "92" : mobilePrefix;
        StringBuilder mobile = new StringBuilder(prefix);
        while (mobile.length() < 10) {
            mobile.append(rng.nextInt(0, 9));
        }
        if (mobile.length() > 10) {
            mobile.setLength(10);
        }
        String domain = (emailDomain == null || emailDomain.isEmpty()) ? "medvista-qa.example.test" : emailDomain;
        String email = (fn + "." + ln + "@").toLowerCase() + domain;
        return new PatientProfile(title, fn, ln, String.valueOf(age), mobile.toString(), gender, email);
    }
}
