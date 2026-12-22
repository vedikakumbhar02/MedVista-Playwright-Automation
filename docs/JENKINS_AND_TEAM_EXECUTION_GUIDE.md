# Jenkins Centralized Dashboard & Team Execution Guide

> **Note:** Jenkins was not installed on the local development workstation at the time this guide was created. The repository contains the production-ready [`Jenkinsfile`](../Jenkinsfile); follow the steps below to deploy and verify it on your Jenkins server.

---

## 1. Prerequisites on the Jenkins Server / Agent

1. **JDK 11+** installed (`java -version`).
2. **Git** installed and accessible on the Jenkins agent `PATH`.
3. **Jenkins Plugins** (Manage Jenkins → Plugins):
   - **Pipeline** (`workflow-aggregator`)
   - **Git Plugin**
   - **Credentials Binding Plugin** (`credentials-binding`)
   - **Allure Jenkins Plugin** (`allure-jenkins-plugin`) — optional if viewing archived single-file HTML report directly
   - **Role-Based Authorization Strategy** (`role-strategy`) — for team access control

---

## 2. Configure Credentials in Jenkins (Never Hardcode Secrets)

Go to **Manage Jenkins → Credentials → System → Global credentials → Add Credentials** (`Kind: Username with password`) and create these exact IDs referenced by `Jenkinsfile`:

| Credential ID | Username Env Var | Password Env Var | Role |
|---|---|---|---|
| `medvista-admin-creds` | `MEDVISTA_ADMIN_USER` | `MEDVISTA_ADMIN_PASS` | Admin / Front Desk / Billing |
| `medvista-doctor-creds` | `MEDVISTA_DOCTOR_USER` | `MEDVISTA_DOCTOR_PASS` | Doctor / Clinical Discharge |
| `medvista-nurse-creds` | `MEDVISTA_NURSE_USER` | `MEDVISTA_NURSE_PASS` | Nurse / Nursing Assessment |

Jenkins masks all `withCredentials` bindings automatically in console logs, and `SecretMasker` redacts tokens/passwords inside Allure attachments and exceptions.

---

## 3. Create the Centralized Pipeline Job

1. Click **New Item** → Name: `MedVista-Central-QA-Automation` → Select **Pipeline** → Click **OK**.
2. Under **Pipeline**:
   - **Definition:** `Pipeline script from SCM`
   - **SCM:** `Git`
   - **Repository URL:** `<your-git-repo-url>`
   - **Branch Specifier:** `*/main` (or `*/develop` for team integration runs)
   - **Script Path:** `Jenkinsfile`
3. Click **Save**, then click **Build Now** once so Jenkins loads the parameterized form from `Jenkinsfile`.

---

## 4. Team-Based Access & Permissions

Using **Manage Jenkins → Security → Role-Based Strategy**:
- **`qa-runner` role (All QA Team Members):** Grant `Overall: Read`, `Job: Read`, `Job: Build`, `Job: Cancel`, `Job: Workspace`, `View: Read`. Do **not** grant `Credentials: View/Manage`.
- **`qa-admin` role (QA Lead / DevOps):** Grant job configuration, credential management, and branch protection maintenance.

---

## 5. How Team Members Execute Tests from Jenkins

1. Open `MedVista-Central-QA-Automation` → Click **Build with Parameters**.
2. Select parameters:
   - **ENVIRONMENT:** `QA`, `UAT`, `STAGING`, or `DEV`
   - **MODULE:** `ALL`, `PATIENT_REGISTRATION`, `OPD`, `ADMISSION`, `INSURANCE`, `NURSING`, `PHARMACY`, `CLINICAL`, `BILLING`, or `DISCHARGE`
   - **EXECUTION_TYPE:** `SMOKE` (`smoke.xml`), `REGRESSION` (`regression.xml`), or `SELECTED_MODULE` (`<module>.xml`)
   - **BROWSER:** `CHROMIUM`, `FIREFOX`, or `WEBKIT`
   - **EXECUTION_MODE:** `SEQUENTIAL` (1 thread) or `PARALLEL` (2 threads by class with thread-isolated storage states and bed reservation)
   - **ALLOW_MUTATIONS:** `false` for safe read-only runs; `true` for full mutating E2E admission/discharge runs
   - **TEST_CLASS:** *(optional)* leave blank to run the suite XML, or type a single class name (e.g. `IpAdmissionModuleTest`)
3. Click **Build**.

---

## 6. Viewing & Downloading Consolidated Allure Reports

After every build (pass or fail), Jenkins archives:
- **`target/allure-report/index.html`** — Standalone single-file consolidated Allure report (includes total/passed/failed/skipped counts, duration, module-wise results, failure screenshots, Playwright traces, and environment/browser info).
- **`target/test-artifacts/**`** — Failure videos and Playwright Trace `.zip` files (open at https://trace.playwright.dev or `npx playwright show-trace <file>.zip`).
- **JUnit Test Result Trend** — Published from `target/surefire-reports/*.xml`.

---

## 7. Troubleshooting Common Issues

| Symptom | Cause | Resolution |
|---|---|---|
| Mutating E2E tests show as **Skipped** | `ALLOW_MUTATIONS` is `false` or role credentials are missing | Enable `ALLOW_MUTATIONS=true` in Jenkins parameters and verify all 3 credential IDs exist. |
| `QA` or `UAT` points to wrong host | Placeholder URLs in `qa.yml` / `uat.yml` | Update `baseUrl`, `apiBaseUrl`, `siteId`, `customerId`, `customerBusinessId` in `src/main/resources/config/environments/{qa,uat}.yml`. |
| Playwright browser launch error on Linux Jenkins | Missing OS browser libs | Run inside the provided `Dockerfile` or install deps via `playwright install-deps`. |
| Parallel runs collide on beds | Shared test environment with very few vacant beds | Switch `EXECUTION_MODE` to `SEQUENTIAL` or ensure at least 2+ vacant (`VCNT`) beds exist. |
