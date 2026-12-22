package com.medvista.qa.extensions;

import com.medvista.qa.config.ConfigManager;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.platform.commons.support.AnnotationSupport;

/**
 * Prevents mutating E2E suites from running unintentionally against shared environments
 * unless allowMutations=true is explicitly passed.
 */
public class MutationGuardCondition implements ExecutionCondition {

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        boolean annotated = AnnotationSupport.isAnnotated(context.getElement(), RequiresMutationAllowance.class)
                || context.getTestClass()
                .map(c -> AnnotationSupport.isAnnotated(c, RequiresMutationAllowance.class))
                .orElse(false);

        if (!annotated) {
            return ConditionEvaluationResult.enabled("Non-mutating test");
        }
        if (ConfigManager.getInstance().isMutationsAllowed()) {
            return ConditionEvaluationResult.enabled("Mutations explicitly enabled");
        }
        return ConditionEvaluationResult.disabled(
                "Skipped mutating test because allowMutations=false. Pass -DallowMutations=true or -Pe2e to execute.");
    }
}
