package com.medvista.qa.extensions;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Safety guard annotation for tests that create or modify records in the target environment
 * (e.g. registering patients, admitting to beds, finalizing bills, discharging).
 * Tests with this annotation are skipped unless -DallowMutations=true (or MEDVISTA_ALLOW_MUTATIONS=true).
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresMutationAllowance {
}
