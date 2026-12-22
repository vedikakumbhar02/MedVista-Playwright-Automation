package com.medvista.qa.extensions;

import com.medvista.qa.config.UserRole;
import com.medvista.qa.security.CredentialProvider;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.platform.commons.support.AnnotationSupport;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Skips tests cleanly when required role credentials are absent from the environment/.env.
 */
public class RoleCredentialsCondition implements ExecutionCondition {

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        Optional<RequiresRoles> methodAnn = AnnotationSupport.findAnnotation(context.getElement(), RequiresRoles.class);
        Optional<RequiresRoles> classAnn = context.getTestClass()
                .flatMap(c -> AnnotationSupport.findAnnotation(c, RequiresRoles.class));

        RequiresRoles annotation = methodAnn.orElse(classAnn.orElse(null));
        if (annotation == null) {
            return ConditionEvaluationResult.enabled("No role credential requirement declared");
        }

        List<String> missing = new ArrayList<>();
        for (UserRole role : annotation.value()) {
            if (CredentialProvider.getOptional(role).isEmpty()) {
                missing.add(role.getUsernameEnvKey() + "/" + role.getPasswordEnvKey());
            }
        }
        if (missing.isEmpty()) {
            return ConditionEvaluationResult.enabled("All required role credentials configured");
        }
        return ConditionEvaluationResult.disabled("Missing required role credentials: " + String.join(", ", missing));
    }
}
