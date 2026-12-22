# Security, Secrets & Maintenance Governance

## 1. Credential & Secret Handling
- **No Hardcoded Secrets:** Usernames, passwords, Base64 credentials, and JWT tokens must never appear in Java files, YAML profiles, test resources, or CI definitions.
- **Resolution Hierarchy:** `System Property (-D...)` > `OS Environment Variable` > `.env` (gitignored).
- **Log & Report Redaction:** `CredentialProvider` immediately registers loaded passwords and their Base64 encodings in `SecretMasker`, which scrubs Bearer tokens, JSON password fields, and registered secrets from console logs, exceptions, and Allure attachments.

## 2. Coding Standards for New Modules
1. Add new UI route hashes and API paths to `config/environments/dev.yml` and `staging.yml`—never hardcode URLs inside Page Objects or Tests.
2. Extend `BasePage` for new screens and reuse `PrimeTableComponent`, `PrimeDropdownComponent`, `PrimeDialogComponent`, and `PrimeToastComponent`.
3. Tag every new test appropriately (`smoke`, `readonly`, `rbac`, `api`, `ui`, `e2e`) and annotate any state-changing test with `@RequiresMutationAllowance`.
4. Annotate role requirements with `@RequiresRoles({UserRole...})` so tests skip gracefully when a CI runner does not inject a specific role secret.
