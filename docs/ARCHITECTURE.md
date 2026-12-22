# Enterprise Framework Architecture

## 1. Layered Design

```mermaid
flowchart TD
    T["JUnit 5 Test Suites (smoke, rbac, api, ui, e2e)"] --> E["JUnit 5 Extensions (Playwright, RoleGuard, MutationGuard)"]
    T --> F["Business Flows & Orchestrator (AuthFlow, IpAdmissionFlow, DischargeAndBillingFlow)"]
    F --> P["Page Objects (Login, Home, FDM, ADT, Clinical, Billing)"]
    F --> A["Playwright API Clients (Auth, Patient, IpAdmission, IpClinical, IpBilling)"]
    P --> C["PrimeNG & Shell Components (PrimeTable, PrimeDropdown, PrimeDialog, PrimeToast, TopBar, Sidebar)"]
    C --> M["PlaywrightManager & RoleSessionManager (ThreadLocal BrowserContext, Trace, Video)"]
    A --> M
    M --> S["ConfigManager & Security Layer (YAML + .env + CredentialProvider + SecretMasker)"]
```

## 2. Design Principles
1. **Strict Separation of Concerns:**
   - **Tests** express business assertions and test intent (`@Epic`, `@Feature`, `@Story`, `@Tag`).
   - **Flows** orchestrate multi-step/multi-role journeys and pass shared state via thread-local `ScenarioContext`.
   - **Pages & Components** encapsulate DOM locators, PrimeNG overlays, and Angular readiness checks—never assertions or raw credentials.
   - **API Clients** reuse Playwright's `APIRequestContext` for fast data setup, state verification, and cleanup without needing a second HTTP client library.
2. **Thread Safety for Parallel Execution:**
   - All browser objects (`Playwright`, `Browser`, `BrowserContext`, `Page`), diagnostics lists, and `IpJourneyState` live in `ThreadLocal` containers.
   - Enable parallel class execution via `-Pci` or `-Dparallel=true -Dthreads=4`.
3. **Environment Portability:**
   - Environment routes, microservice paths, `siteId`, `customerId`, and `customerBusinessId` live in `src/main/resources/config/environments/<env>.yml`, switchable at runtime via `-Denv=dev|staging`.
