package com.medvista.qa.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.medvista.qa.api.models.AuthToken;
import com.medvista.qa.api.models.UserProfile;
import com.medvista.qa.config.ConfigManager;
import com.medvista.qa.config.EnvironmentConfig;
import com.medvista.qa.config.UserRole;
import com.medvista.qa.security.CredentialProvider;
import com.microsoft.playwright.APIResponse;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Auth &amp; UMS microservice API client (/ltauth/* and /ums/*).
 */
public class AuthApiClient {

    private final ApiClient client;
    private final EnvironmentConfig env;

    public AuthApiClient(ApiClient client) {
        this.client = client;
        this.env = ConfigManager.getInstance().environment();
    }

    public AuthToken login(UserRole role) {
        CredentialProvider.Credentials creds = CredentialProvider.getRequired(role);
        return login(creds.getUsername(), creds.getPasswordBase64());
    }

    public AuthToken login(String username, String passwordBase64) {
        Map<String, String> payload = new HashMap<>();
        payload.put("username", username);
        payload.put("password", passwordBase64);

        JsonNode root = null;
        ApiException lastErr = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                root = client.postJson(env.endpointPath("login"), payload);
                lastErr = null;
                break;
            } catch (ApiException e) {
                lastErr = e;
                String msg = e.getMessage() != null ? e.getMessage() : "";
                if (attempt < 3 && msg.contains("access_token cannot be null")) {
                    try {
                        Thread.sleep(1_500L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw e;
                    }
                    continue;
                }
                throw e;
            }
        }
        if (root == null) {
            throw lastErr != null ? lastErr : new IllegalStateException("Login failed with empty response");
        }
        JsonNode tokenNode = root.has("token") ? root.get("token") : root;
        try {
            AuthToken token = ApiClient.JSON.treeToValue(tokenNode, AuthToken.class);
            if (token.getAccessToken() == null || token.getAccessToken().isEmpty()) {
                throw new IllegalStateException("Login response did not contain access_token");
            }
            client.setBearerToken(token.getAccessToken());
            return token;
        } catch (Exception e) {
            throw new IllegalStateException("Unable to map AuthToken from login response", e);
        }
    }

    public APIResponse loginRaw(String username, String passwordBase64) {
        Map<String, String> payload = new HashMap<>();
        payload.put("username", username);
        payload.put("password", passwordBase64);
        return client.postRaw(env.endpointPath("login"), payload);
    }

    public UserProfile getUserProfile(String username) {
        String normalizedUser = username.trim().toLowerCase(java.util.Locale.ROOT);
        String encodedUser = URLEncoder.encode(normalizedUser, StandardCharsets.UTF_8).replace("+", "%20");
        String path = env.endpointPath("userProfile").replace("{username}", encodedUser);
        JsonNode root = client.getJson(path);
        JsonNode data = root.path("data");
        JsonNode userNode = data.path("user");

        UserProfile profile = new UserProfile();
        profile.setUsername(userNode.path("username").asText(username));
        profile.setCoreUserId(userNode.path("coreUserId").asLong(0L));
        profile.setFullDisplayName(userNode.path("fullDisplayName").asText(""));
        profile.setCustomerBusinessId(userNode.path("customerBusinessId").asLong(env.getCustomerBusinessId()));

        java.util.Set<String> roleNames = new java.util.LinkedHashSet<>();
        java.util.Set<String> roleCodes = new java.util.LinkedHashSet<>();
        collectRolesRecursively(root, roleNames, roleCodes);
        if (roleCodes.isEmpty()) {
            org.apache.logging.log4j.LogManager.getLogger(AuthApiClient.class)
                    .warn("No roleCodes found in /ums/user/profile; root keys={}", root.toString().substring(0, Math.min(400, root.toString().length())));
        }
        if (profile.getDefaultSiteId() == 0L) {
            profile.setDefaultSiteId(env.getSiteId());
        }
        profile.setRoleNames(new ArrayList<>(roleNames));
        profile.setRoleCodes(new ArrayList<>(roleCodes));
        return profile;
    }

    private static void collectRolesRecursively(JsonNode node, java.util.Set<String> roleNames, java.util.Set<String> roleCodes) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                collectRolesRecursively(child, roleNames, roleCodes);
            }
            return;
        }
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                String key = entry.getKey().toLowerCase();
                JsonNode val = entry.getValue();
                if (key.contains("role") && val.isArray()) {
                    for (JsonNode r : val) {
                        if (r.isTextual()) {
                            roleCodes.add(r.asText());
                        } else if (r.isObject()) {
                            if (r.hasNonNull("name")) {
                                roleNames.add(r.get("name").asText());
                            } else if (r.hasNonNull("roleName")) {
                                roleNames.add(r.get("roleName").asText());
                            }
                            for (String codeKey : List.of("identifierCode", "identifier", "roleIdentifierCode", "roleIdentifier", "roleGroupIdentifier", "roleCode", "code")) {
                                if (r.hasNonNull(codeKey) && !r.get(codeKey).asText().isEmpty()) {
                                    roleCodes.add(r.get(codeKey).asText());
                                    break;
                                }
                            }
                        }
                    }
                } else {
                    collectRolesRecursively(val, roleNames, roleCodes);
                }
            });
        }
    }

    public JsonNode getApplicationComponents(long customerBusinessId, long userId, List<String> roleCodes) {
        String rolesCsv = String.join(",", roleCodes);
        String encodedRoles = URLEncoder.encode(rolesCsv, StandardCharsets.UTF_8);
        return client.getJson(env.endpointPath("appComponents")
                + "?customerBusinessId=" + customerBusinessId
                + "&userId=" + userId
                + "&roles=" + encodedRoles);
    }

    public void logout() {
        try {
            client.postRaw(env.endpointPath("logout"), new HashMap<>());
        } finally {
            client.setBearerToken(null);
        }
    }
}
