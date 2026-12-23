# Utkal MedVista Centralized QA Automation Framework

**Java 11 + Playwright + TestNG (Centralized Suites) + JUnit 5 (Backward-Compatible) + Allure + Jenkins CI/CD** automation platform for **MedVista / VistaMax HIS**.

---

## Architecture Highlights

- **Centralized Multi-Module Design:** Supports 9 hospital modules (`Patient Registration`, `OPD`, `IP Admission`, `Insurance`, `Nursing`, `Pharmacy`, `Clinical`, `Billing`, `Discharge`) sharing a single reusable core (Browser Management, Role-Based Sessions, Page Objects, API Clients, Master-Data Discovery, Test Data, and Allure Reporting).
- **Dual Test Runner Compatibility:**
  - **TestNG (`-Ptestng`)** drives centralized XML suites (`smoke.xml`, `regression.xml`, `admission.xml`, `insurance.xml`, `billing.xml`, `discharge.xml`, `all-tests.xml`, plus per-module XMLs) and Jenkins parameterized execution.
  - **JUnit 5 (default)** preserves 100% backward compatibility with all existing JUnit 5 suites (`-Psmoke`, `-Papi`, `-Preadonly`, `-Prbac`, `-Pe2e`).
- **Parallel-Safe Isolation:** ThreadLocal `PlaywrightManager` & `ScenarioContext`, thread-isolated `RoleSessionManager` storage states in `PARALLEL` mode, and `IpAdmissionFlow` in-JVM vacant bed reservation to prevent bed collisions.
- **Dynamic Master-Data Resilience:** `MasterDataResolver` and `PrimeDropdownComponent` fallbacks adapt automatically when wards, beds, departments, physicians, TPAs, price books, or invoice prefixes change.
- **Enterprise Security & Observability:** Zero hardcoded credentials (`CredentialProvider` + `SecretMasker`), mutation safety guard (`allowMutations=false` by default), automatic Allure `environment.properties`, failure screenshots, Playwright Trace `.zip`, failure videos, and HTTP/console error logs.

---

## Project Folder Structure

```text
utkal-medvista-playwright-framework/
├── Jenkinsfile                             # Parameterized Jenkins CI/CD pipeline
├── CONTRIBUTING.md                         # Git branching strategy & team onboarding guide
├── Dockerfile                              # Containerized Playwright Java image
├── pom.xml / mvnw / mvnw.cmd               # Maven 3.9.9 + Java 11 + Playwright + TestNG + JUnit 5 + Allure
├── .env.example                            # Credential template (copy to .env; never commit .env)
├── docs/
│   ├── JENKINS_AND_TEAM_EXECUTION_GUIDE.md # Jenkins setup, RBAC permissions, troubleshooting
│   └── ...                                 # Architecture, locator, security & CI docs
└── src/
    ├── main/
    │   ├── java/com/medvista/qa/
    │   │   ├── config/                     # ConfigManager, EnvironmentConfig, IpFlowConfig, UserRole
    │   │   ├── security/                   # CredentialProvider, SecretMasker
    │   │   ├── core/                       # PlaywrightManager, BrowserFactory, RoleSessionManager, ScenarioContext, AllureEnvironmentWriter
    │   │   ├── api/                        # Microservice API clients + MasterDataResolver + DTOs
    │   │   ├── ui/base/ & ui/components/   # BasePage, PrimeDropdownComponent, PrimeTableComponent, etc.
    │   │   ├── ui/pages/                   # Shared Page Objects (auth, home, fdm, adt, clinical, billing)
    │   │   ├── flows/                      # Reusable multi-role business flows & orchestrators
    │   │   └── data/                       # TestDataFactory & JsonDataLoader
    │   └── resources/config/
    │       ├── framework.yml
    │       └── environments/{dev,qa,uat,staging}.yml
    └── test/
        ├── java/com/medvista/qa/
        │   ├── extensions/                 # JUnit 5 BaseTest & PlaywrightExtension
        │   ├── testng/                     # TestNgBaseTest (shared TestNG lifecycle & guards)
        │   └── tests/
        │       ├── modules/                # Centralized TestNG module suites
        │       │   ├── registration/       # PatientRegistrationModuleTest
        │       │   ├── opd/                # OpdModuleTest
        │       │   ├── admission/          # IpAdmissionModuleTest
        │       │   ├── insurance/          # IpInsuranceModuleTest
        │       │   ├── nursing/            # NursingModuleTest
        │       │   ├── pharmacy/           # PharmacyModuleTest
        │       │   ├── clinical/           # ClinicalModuleTest
        │       │   ├── billing/            # BillingModuleTest
        │       │   └── discharge/          # DischargeModuleTest
        │       └── {smoke,rbac,api,ui,e2e}/ # Existing JUnit 5 suites (fully preserved)
        └── resources/
            ├── suites/                     # TestNG XML suites (smoke, regression, admission, insurance, billing, discharge, all-tests, + module XMLs)
            └── testdata/                   # ip-clinical-defaults.json, ip-insurance-defaults.json
```

---

## Fresh Clone Setup (Windows / Team Machines)

### Prerequisites
- **Java:** JDK 11 or higher (`java -version`) — enforced by `maven-enforcer-plugin` (`[11,)`), compiles with `--release 11`.
- **Maven:** No global Maven install required — use the bundled Maven Wrapper `.\mvnw.cmd` (`Maven 3.9.9`, enforced `[3.9.0,)`).
- **Git:** Git for Windows (`git --version`).

### 1. Clone, Configure Credentials & Install Playwright Browser
```powershell
git clone https://github.com/vedikakumbhar1002/MedVista-Playwright-Automation.git
cd MedVista-Playwright-Automation
git checkout develop

# Create your local .env file from template (NEVER commit .env)
Copy-Item .env.example .env
# Edit .env and fill MEDVISTA_ADMIN_USER/PASS, MEDVISTA_DOCTOR_USER/PASS, MEDVISTA_NURSE_USER/PASS

# Compile & install Playwright Chromium browser (one-time per machine)
.\mvnw.cmd test-compile exec:java -e "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=install chromium"
```

## Local Execution Commands

### 1. Centralized TestNG Suites (`-Ptestng`)
```powershell
# Run ALL TestNG modules (read-only by default; mutating E2E tests skip unless -DallowMutations=true)
.\mvnw.cmd test -Ptestng "-DsuiteXmlFile=src/test/resources/suites/all-tests.xml" -Denv=qa -Dheadless=true

# Run Smoke suite on QA (headless)
.\mvnw.cmd test -Ptestng "-DsuiteXmlFile=src/test/resources/suites/smoke.xml" -Denv=qa -Dheadless=true

# Run a single module (e.g. billing.xml, discharge.xml, admission.xml, insurance.xml)
.\mvnw.cmd test -Ptestng "-DsuiteXmlFile=src/test/resources/suites/billing.xml" -Denv=qa -Dheadless=true

# Run Insurance E2E module with mutations enabled & visible browser
.\mvnw.cmd test -Ptestng "-DsuiteXmlFile=src/test/resources/suites/insurance.xml" -Denv=qa -DallowMutations=true -Dheadless=false -DslowMo=400

# Run ALL modules in controlled parallel mode (2 threads by class)
.\mvnw.cmd test -Ptestng "-DsuiteXmlFile=src/test/resources/suites/all-tests.xml" -Denv=qa -DexecutionMode=PARALLEL -DtestngParallel=classes -Dthreads=2 -Dheadless=true

# Run a single TestNG class without editing any XML or Java file
.\mvnw.cmd test -Ptestng -Dtest=BillingModuleTest -Denv=qa -Dheadless=true
```

### 2. Existing JUnit 5 Suites (Backward-Compatible)
```powershell
# Non-mutating verification suite (Smoke, RBAC, API Contracts, Read-Only UI)
.\mvnw.cmd test -Dheadless=true

# Full Self-Pay & Insurance E2E
.\mvnw.cmd test -Pe2e -Dheadless=false -DslowMo=400
```

### 3. Generate & Open Consolidated Allure Report
```powershell
.\mvnw.cmd allure:report
Start-Process .\target\allure-report\index.html
```

---

## Team Collaboration & Jenkins CI/CD

- **Adding new scripts & Git branching:** See [CONTRIBUTING.md](CONTRIBUTING.md).
- **Jenkins setup, credentials, RBAC permissions & troubleshooting:** See [docs/JENKINS_AND_TEAM_EXECUTION_GUIDE.md](docs/JENKINS_AND_TEAM_EXECUTION_GUIDE.md).
