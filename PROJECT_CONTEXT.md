# Utkal MedVista Playwright QA Framework — Project Context

**Target Application:** MedVista / VistaMax HIS (`https://utkal-dev.medvistaglobal.com/#/auth/login`)  
**Tech Stack:** Java 11 (`11.0.32.1`), Apache Maven Wrapper `mvnw.cmd` (`3.9.9`), Playwright Java, JUnit 5 (`5.11.4`), Allure (`2.29.1`)  
**Workspace Root:** `C:\Users\vedik\.gemini\antigravity\scratch\utkal-medvista-playwright-framework`

---

## 1. Security & Credentials Convention
Plaintext passwords and tokens are **never** stored in source files, YAML configs, docs, or context files. Supply role credentials only through `.env` (gitignored) or shell environment variables before running tests:

| Role Enum | Purpose in E2E | Env Vars Required |
|---|---|---|
| `UserRole.ADMIN` | Registration, Admission, Billing Verification, Dept Clearance, Final Discharge & Bed Cleanup | `MEDVISTA_ADMIN_USER`, `MEDVISTA_ADMIN_PASS` |
| `UserRole.NURSE` | Arrival Pending, Nursing Admission Assessment, Admitted Status, Clinical Case Sheet UI | `MEDVISTA_NURSE_USER`, `MEDVISTA_NURSE_PASS` |
| `UserRole.DOCTOR` | Initiate Discharge, Order Reconciliation, Clinical Discharge, Ready to Bill UI | `MEDVISTA_DOCTOR_USER`, `MEDVISTA_DOCTOR_PASS` |
| `UserRole.PHARMACY` | Pharmacy Dispensing, Store Clearance, Inventory / Pharmacy Workflows | `MEDVISTA_PHARMACY_USER`, `MEDVISTA_PHARMACY_PASS` |

Runtime safety guards:
- `@RequiresMutationAllowance` skips mutating E2E tests unless `-DallowMutations=true` (or `-Pe2e`) is passed explicitly.
- `@RequiresRoles` skips tests cleanly when required role env vars are absent.
- `SecretMasker` redacts sensitive values and bearer tokens in exceptions and Allure logs.

---

## 2. Key Files & Test Entry Points

- **End-to-End Test:** `src/test/java/com/medvista/qa/tests/e2e/IpAdmissionToDischargeE2ETest.java`
- **Read-Only / Contract Test Suites:**
  - `src/test/java/com/medvista/qa/tests/smoke/AuthAndNavigationSmokeTest.java`
  - `src/test/java/com/medvista/qa/tests/rbac/RoleAccessControlTest.java`
  - `src/test/java/com/medvista/qa/tests/api/IpLifecycleApiContractTest.java`
  - `src/test/java/com/medvista/qa/tests/ui/AdtAndClinicalScreensUiTest.java`
- **Orchestrator & Business Flows (`src/main/java/com/medvista/qa/flows/`):**
  - `IpEndToEndOrchestrator.java` — Chains Step 1 (Admin Register & Admit) -> Step 2 (Nurse Ack & Case Sheet) -> Step 3 (Doctor Clinical Discharge & Ready to Bill) -> Step 4 (Admin Billing Queue, Dept Clearance, Final Discharge & Discharged Queue)
  - `AuthFlow.java`, `PatientRegistrationFlow.java`, `IpAdmissionFlow.java`, `NursingAndClinicalFlow.java`, `DischargeAndBillingFlow.java`
- **API Clients (`src/main/java/com/medvista/qa/api/`):**
  - `ApiClient.java`, `AuthApiClient.java`, `PatientApiClient.java`, `IpAdmissionApiClient.java`, `IpClinicalApiClient.java`, `IpBillingApiClient.java`
- **Core & PrimeNG UI Layer (`src/main/java/com/medvista/qa/core/`, `ui/`):**
  - `PlaywrightManager.java`, `BrowserFactory.java`, `RoleSessionManager.java`, `ScenarioContext.java`
  - `BasePage.java`, `PrimeDropdownComponent.java`, `PrimeTableComponent.java`, `SidebarMenuComponent.java`, `TopBarComponent.java`, `PrimeDialogComponent.java`, `PrimeToastComponent.java`
- **Environment Configs:** `src/main/resources/config/framework.yml`, `src/main/resources/config/environments/{dev,staging}.yml`, `src/test/resources/testdata/ip-clinical-defaults.json`

---

## 3. Verified Live App Behavior & Implemented Fixes

1. **Angular / PrimeNG Dropdown & Autocomplete Quirks:**
   - Java `Pattern.quote()` emits `\Q...\E`, which fails in Chromium JS `RegExp` inside Playwright `hasText` filters — fixed in `PrimeDropdownComponent` (`findFieldContainer`) using JS-safe regex escaping.
   - PrimeNG dropdown filter inputs retain prior search text across open/close — `PrimeDropdownComponent` clears `input.p-dropdown-filter` on open and retry fallback.
   - Admitting Physician (`#physician` `<p-autocomplete>`) uses server-side debounced autocomplete (`/core/user/details/2?...&roleProperties=ADMITTING_PHYSICIAN`), so `selectAutocomplete` uses `pressSequentially(..., setDelay(60))` and waits for matching visible option text instead of single-shot `fill()`.
2. **Vacant Bed & Ward Resolution:**
   - `/core/get/vacant/bed/List?customerBussinessId=2` omits `wardName` and uses `identifierCode` instead of `bedIdentifier` — `IpAdmissionApiClient.getVacantBeds()` now enriches ward metadata via `/ipd/ward/details` (`mdmHisLocationId` / `id`) and extracts `bedIdentifier` / `identifierCode`.
   - `NewIpAdmissionPage.selectBedAllotment` tries preferred ward/room/bed with short timeout (`3s`) and safely falls back to `GENERAL WARD B4` while syncing actual selected ward/room/bed into `BedInfo`.
3. **Drawer Sidebar & Topbar Quirks:**
   - MedVista uses `.layout-container.layout-drawer`; Playwright starts pointer at `(0, 0)`, triggering hover expansion. `SidebarMenuComponent.ensureCollapsedAndMovePointerClear()` moves mouse to `(900, 360)` first and waits `300ms` before checking width.
   - `<app-topbar>` patient search uses an icon `<span class="custom-button"><i class="pi pi-search">`, not `<button aria-label="Search">`. Updated `TopBarComponent.searchTopFilter` and short-circuited `NursingDashboardPage` / `DischargeAndBillingFlow` when row is already visible.
   - Angular hash navigation: `BasePage.waitForRouteHash` uses `page.waitForFunction` against `window.location.href` to avoid missing synchronous hash transitions, and `ClinicalCaseSheetPage.waitUntilLoaded()` verifies workbench readiness (`Order Basket`).
4. **Mandatory IP Pharmacy Clearance (`PHC-422-DECISION`):**
   - `POST /ipd-clinical/clinical/discharge` on `utkal-dev` returns `HTTP 422 (PHC-422-DECISION)` when store clearance (e.g., `IP PHARMACY`) is pending.
   - Added `pharmacyCounters` (`/ipd/opd/counters?billingSource=PHARMACY`) and `pharmacyPendingItems` (`/inventory/pharmacy/encounters/{encounterId}/pending-items`) to `dev.yml` / `staging.yml`.
   - Added `IpClinicalApiClient.completePharmacyStoreClearance(...)` (`eventIdentifier: "PHARMA_DEPARTMENT_CLEARANCE"`, `decision: "NONE_PENDING"`, store `mdmHisLocationId`/`storeId`/`snapshotHash`) and automatic retry on `PHC-422-DECISION` in `DischargeAndBillingFlow.performClinicalDischargeViaApi(...)`.
5. **Discharge Summary Completion, Sign-Off & Queue Filter (`#/adt/discharge-request-approval/dischargesummary`):**
   - Completing Discharge Summary requires 3 sequential steps (`DOCTOR` / Admitting Physician): `POST /ipd-clinical/discharge/summary` -> `POST /ipd-clinical/draft/discharge/summary` (`dischargeSummaryStatus: "Completed"`) -> `POST /ipd-clinical/discharge/summary/completion` (`signOffStatus: "Completed"`).
   - `#/adt/discharge-request-approval/dischargesummary` defaults to `Type = Clinical Discharge Initiated`, hiding patients whose Final Discharge is completed (`DISCHARGE`). `DischargeSignOffPage.filterDischargeApprovalSummary("Final Discharge Completed", ...)` switches `<lib-search-discharge-summary>` to `Final Discharge Completed` before verifying both `Completion Status` and `Sign OFF Status` are `Completed`.
6. **IP Billing, 10-Item Service Charges & Final Bill (`#/adt/ip-billing/ip/finalized-bills`):**
   - Final Bill only displays patients with a finalized invoice (`admStatus='IP-J-ST-F','IPJS-CDC'`). Zero-charge stays show only `Add Items` / `Discharge Without Billing`.
   - `IpClinicalApiClient.completeAllRequiredDepartmentClearances(...)` clears all 7 non-Pharmacy departments (`Lab`, `Radiology`, `Physiotherapy`, `Haemodialysis`, `OT`, `Diet`, `Clinical`) with `isDepartmentCompleted: true`.
   - `IpBillingApiClient` queries `GET /ipd/price/book/service/items` (price book `21`), picks the 10 cheapest distinct non-tangible services priced `> 0` (excluding `Brought forward`), posts them via `POST /ipd/sales/order/items`, resolves `salesOrderId` via `GET /ipd/ip/get/sales/orders`, creates a draft invoice (`POST /ipd/generate/invoice`, `isDraftInvoice: true`), and finalizes it (`isDraftInvoice: false`).
   - `DischargeAndBillingFlow.verifyFinalDischargedPatientInUi` verifies the discharged patient appears in **Final Bill** (`#/adt/ip-billing/ip/finalized-bills`) with an `INVS` invoice number.

---

## 4. Current Execution Status

- **Live E2E (`IpAdmissionToDischargeE2ETest`, `-Pe2e`):** Covers:
  - `ADMIN`: Express Patient Registration -> Vacant Bed Lookup (`GENERAL WARD B4` + `/ipd/ward/details`) -> New IP Admission UI
  - `NURSE`: Arrival Pending -> Admit Nursing Assessment -> Admitted -> Complete Admission Process -> Clinical Case Sheet UI
  - `DOCTOR`: Initiate Discharge -> Order Reconciliation -> Discharge Summary Creation, Completion (`draft/discharge/summary`), and Admitting Doctor Sign-Off (`discharge/summary/completion`) -> automatic `PHARMA_DEPARTMENT_CLEARANCE` (`IP PHARMACY`) on `PHC-422-DECISION` -> Complete Clinical Discharge -> Discharge Order (`#/inpatient/discharge-order`)
  - `ADMIN`: IP Open Bills / DNFB UI -> Department Clearance (`Clinical`) -> Discharge Bed Ready -> Final Discharge (`DISC_CMPT`) -> Discharged Patient Queue (`#/inpatient/ip-discharge`) & ADT Discharge Summary Queue (`#/adt/discharge-request-approval/dischargesummary`, verifying both Completion Status & Sign OFF Status = Completed) -> `@AfterEach` bed release (`vacateBed` `VCNT`)

---

## 5. Run Commands

1. **Non-mutating verification (Smoke, API Contracts, RBAC, Read-Only UI):**
   ```powershell
   .\mvnw.cmd test -Dheadless=true
   ```
2. **Full mutating IP Admission -> Discharge E2E:**
   ```powershell
   .\mvnw.cmd test -Pe2e -Dheadless=true
   ```
3. **Generate Allure HTML Report:**
   ```powershell
   .\mvnw.cmd allure:report
   ```
