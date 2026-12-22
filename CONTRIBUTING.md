# Contributing to the MedVista Centralized QA Automation Framework

This guide explains how every QA team member contributes new Playwright Java automation scripts into the single shared repository without duplicating shared components or leaking credentials.

---

## 1. Git Branching Strategy

| Branch | Purpose | Protection Rules |
|---|---|---|
| `main` | Stable, approved production-ready automation executed by nightly/release Jenkins jobs | PR required, 1+ reviewer approval, green CI compile & smoke suite |
| `develop` | Integrated team development branch combining completed module features | PR required from `feature/*` branches |
| `feature/patient-registration` | Patient Registration & Front Desk scripts | Branched from `develop` |
| `feature/opd` | OPD workflow scripts | Branched from `develop` |
| `feature/ip-admission` | IP Admission & Bed Management scripts | Branched from `develop` |
| `feature/insurance` | Insurance Admission, Split Auth & TPA Billing scripts | Branched from `develop` |
| `feature/nursing` | Nursing Ack & Assessment scripts | Branched from `develop` |
| `feature/pharmacy` | IP/OP Pharmacy & Store Clearance scripts | Branched from `develop` |
| `feature/clinical` | Clinical Station & Order Basket scripts | Branched from `develop` |
| `feature/billing` | IP Billing, Services & Invoice scripts | Branched from `develop` |
| `feature/discharge` | Clinical & Final Discharge scripts | Branched from `develop` |

---

## 2. Step-by-Step Team Workflow

1. **Clone the repository (one-time):**
   ```bash
   git clone <your-git-repo-url>
   cd utkal-medvista-playwright-framework
   ```
2. **Create local credentials file (NEVER commit `.env`):**
   ```powershell
   Copy-Item .env.example .env
   ```
   Fill in your QA/dev role credentials in `.env` (already ignored by `.gitignore`).
3. **Sync `develop` and create your feature branch:**
   ```bash
   git checkout develop
   git pull origin develop
   git checkout -b feature/ip-admission
   ```
4. **Add your automation script in your module package:**
   - Place TestNG module tests under `src/test/java/com/medvista/qa/tests/modules/<module>/`.
   - Extend `TestNgBaseTest` so your test automatically inherits Playwright lifecycle, Allure environment metadata, failure screenshots, Playwright traces, video capture, and credential/mutation guards.
   - Reuse shared components — **do not duplicate** `PlaywrightManager`, `RoleSessionManager`, `AuthFlow`, `PrimeDropdownComponent`, `ApiClient`, or existing Page Objects.
   - Tag every `@Test` method with appropriate groups (e.g., `groups = {"regression", "billing", "readonly"}` or `{"regression", "admission", "e2e"}`).
   - Add `requireRoles(...)` and (for mutating tests) `requireMutationsAllowed()` at the top of your test method.
5. **Verify locally before committing:**
   ```powershell
   .\mvnw.cmd test-compile
   .\mvnw.cmd test -Ptestng -DsuiteXmlFile=src/test/resources/suites/<your-module>.xml -Dheadless=true
   ```
6. **Commit and push:**
   ```bash
   git status
   git add src/
   git commit -m "feat(billing): add IP open bills validation test"
   git push -u origin feature/ip-admission
   ```
7. **Open a Pull Request (PR):**
   - Target branch: `develop` (and periodically release `develop` → `main`).
   - Verify no secrets, `.env` files, `target/`, or hardcoded credentials are in the diff.
   - After reviewer approval and green build, merge via Squash or Merge Commit.

---

## 3. Coding & Parallel-Safety Rules

- **Zero hardcoded credentials or production patient data:** Always use `CredentialProvider` and `TestDataFactory`.
- **Thread-safe test data:** Never share mutable fields across test methods. Use `ScenarioContext.journey()` (ThreadLocal) and `TestDataFactory.newSyntheticIpPatient()`.
- **Clean up allocated resources:** Any mutating IP test must release allocated beds in `@AfterMethod(alwaysRun = true)` via `DischargeAndBillingFlow.releaseAllocatedBedIfNeeded(UserRole.ADMIN)`.
- **No `Thread.sleep()`:** Use `BasePage.waitForAngularSettled()`, `runAndWaitForApi(...)`, and Playwright `Locator.waitFor(...)`.
- **Keep business rules intact:** Never bypass MedVista server validations or hardcode fake API responses for MedVista endpoints.
