package com.medvista.qa.data;

import com.medvista.qa.api.models.PatientRecord;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Generates collision-free synthetic hospital test patients for parallel CI runs.
 */
public final class TestDataFactory {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final List<String> FIRST_NAMES = List.of(
            "Aarav", "Vivaan", "Aditya", "Rohan", "Siddharth",
            "Ananya", "Diya", "Isha", "Meera", "Neha");
    private static final List<String> LAST_NAMES = List.of(
            "Patel", "Mohanty", "Panda", "Mishra", "Nayak", "Sahoo", "Das", "Rao");

    private TestDataFactory() {
    }

    public static PatientRecord newSyntheticIpPatient() {
        String first = FIRST_NAMES.get(RANDOM.nextInt(FIRST_NAMES.size()));
        String last = LAST_NAMES.get(RANDOM.nextInt(LAST_NAMES.size())) + "QA" + (100 + RANDOM.nextInt(900));
        int age = 22 + RANDOM.nextInt(40);
        LocalDate dob = LocalDate.now().minusYears(age).withDayOfYear(15);

        PatientRecord patient = new PatientRecord();
        patient.setSalutation("Mr");
        patient.setFirstName(first);
        patient.setLastName(last);
        patient.setFullName(first + " " + last);
        patient.setGender("M");
        patient.setAge(age);
        patient.setDobDisplay(dob.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        patient.setDobEpochMs(dob.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli());
        patient.setMobile("9" + String.format("%09d", RANDOM.nextInt(1_000_000_000)));
        patient.setNationality("Indian");
        return patient;
    }
}
