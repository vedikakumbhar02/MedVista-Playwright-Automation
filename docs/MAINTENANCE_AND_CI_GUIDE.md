# Maintenance, Troubleshooting & CI/CD Operations Guide

## 1. Local Execution Commands

| Goal | Command |
| :--- | :--- |
| Compile framework & tests | `.\mvnw.cmd test-compile` |
| Install Playwright Chromium | `.\mvnw.cmd exec:java -e "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=install chromium"` |
| Run Smoke Suite (Read-Only) | `.\mvnw.cmd test -Psmoke` |
| Run API Contract Suite | `.\mvnw.cmd test -Papi` |
| Run RBAC Suite | `.\mvnw.cmd test -Prbac` |
| Run Read-Only IP Screen Walkthrough | `.\mvnw.cmd test -Preadonly` |
| Run Full Mutating IP E2E | `.\mvnw.cmd test -Pe2e` |
| Run Headed with Slow-Mo | `.\mvnw.cmd test -Psmoke -Dheadless=false -DslowMo=200` |
| Generate Allure HTML Report | `.\mvnw.cmd allure:report` |

## 2. CI/CD Pipelines Included
- **GitHub Actions (`.github/workflows/e2e-ci.yml`):** Supports manual `workflow_dispatch` inputs (`environment`, `suite_profile`, `allow_mutations`) and weekday scheduled non-mutating regression runs. Caches `~/.m2` and `~/.cache/ms-playwright`, builds Allure HTML reports, and uploads Playwright Traces/Videos on failure.
- **Jenkins (`Jenkinsfile`):** Declarative pipeline using `withCredentials` bindings (`medvista-admin-creds`, `medvista-doctor-creds`, `medvista-nurse-creds`) and archives Allure + Surefire reports.
- **Docker (`Dockerfile`):** Uses official `mcr.microsoft.com/playwright/java:v1.49.0-jammy` image with pre-resolved Maven dependencies for deterministic headless container runs.

## 3. Debugging Failures with Playwright Trace Viewer
When any UI test fails, `PlaywrightExtension` saves `target/test-artifacts/traces/<Class>_<Method>.zip` and attaches it to Allure. Open any trace locally with:
```powershell
.\mvnw.cmd exec:java -e "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=show-trace target/test-artifacts/traces/<trace>.zip"
```

## 4. Extending for New Hospital Modules (OPD / Emergency / Pharmacy / Lab / PO-GRN)
1. Add route hash keys & API endpoint paths to `config/environments/dev.yml` and `staging.yml`.
2. Add API client methods under `com.medvista.qa.api.*`.
3. Create thin `BasePage` subclasses under `com.medvista.qa.ui.pages.<module>` using PrimeNG wrappers (`PrimeTableComponent`, `PrimeDropdownComponent`, `PrimeDialogComponent`).
4. Orchestrate cross-role sequences in `com.medvista.qa.flows.*` and tag tests (`@Tag("smoke")`, `@Tag("e2e")`, `@RequiresMutationAllowance`).
