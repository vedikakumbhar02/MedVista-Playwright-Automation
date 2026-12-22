# IP Admission through Final Discharge — Automation Blueprint

## 1. Domain State Machine & Multi-Role Workflow

The MedVista HIS Inpatient lifecycle transitions across **seven microservices** (`ltauth`, `ums`, `core`, `ipd`, `ipd-clinical`, `inventory`/`phlebotomy`/`lis`, `report`) and **multiple hospital roles**:

```mermaid
flowchart LR
    S1["1. Express Patient Registration (FDM)"] --> S2["2. Vacant Bed Lookup & IP Admission (ADT)"]
    S2 --> S3["3. Nursing Ack & Admit Assessment (IPD)"]
    S3 --> S4["4. Doctor Clinical Session & Orders (Clinical Station)"]
    S4 --> S5["5. Pharmacy & Lab Fulfillment (Optional / Domain)"]
    S5 --> S6["6. Initiate Discharge & Clinical Discharge (Doctor)"]
    S6 --> S7["7. Discharge Order: Ready to Bill (ADT/Clinical)"]
    S7 --> S8["8. IP Bill Preparation, Draft/Final Invoice & Payment (Billing)"]
    S8 --> S9["9. Department Clearance & Final Discharge (Admin/Nurse)"]
    S9 --> S10["10. Bed Vacate / Housekeeping Reset (ADT/Cleanup)"]
```

## 2. Why Pure Single-Browser UI Scripting Fails at Scale
- **Cross-role barriers:** Queues such as `#/inpatient/dischargesignoff` scope records to the logged-in `physicianId`, and actions like `Ready to Bill` only render after `Clinical Discharge Complete`. Logging in and out through the UI profile modal 5+ times per test adds flakiness and minutes of overhead.
- **Data collisions:** Hardcoded patient IDs or occupied beds cause parallel CI builds to fail immediately.
- **Stage coupling:** If registration breaks, downstream billing/discharge UI tests shouldn't become unrunnable or lose signal.

## 3. Framework Strategy Implemented
1. **`RoleSessionManager` (Isolated `BrowserContext` per Role):** Caches per-role `storageState` (`target/storage-state/<env>-<role>.json`) and isolates each role in a clean `BrowserContext`. Live inspection proved that opening Case Sheet starts an Angular `setInterval` calling `/ipd-clinical/diet/v2/order/history` that leaks `401` polling after in-tab logout and triggers stale encounter `403`s across user switches—fresh `BrowserContext` isolation eliminates that entire class of flakiness.
2. **RBAC Role Matrix Observed on `utkal-dev`:**
   - **Admin (`admin@medvista`):** Full ADT, IP Billing counters, and IPD access; excludes `Inventory` and `User & Role Management`.
   - **Doctor (`Akshata.d`):** 29 tiles including `Clinical-station` and `Inventory`; sees `Initiate Clinical Discharge` and clinical orders.
   - **Nurse (`kavya d`):** 15 tiles (`Nurse-IP`), full 29-item `In Patient` clinical sidebar, heavily scoped 6-item `ADT` sidebar, no `Inventory`.
   - **Purchase/Physician (`Akash`):** `Purchase Manager` default + `Physician`, lacks IP Billing edit/counter access (`Continue` on Open Bills non-functional).
3. **Dual Execution Modes (Full UI + Hybrid API Seeding):**
   - Full smoke E2E chains UI registration -> UI admission -> Case Sheet verification -> UI `Ready to Bill` -> UI Bill Preparation -> Final Discharge verification.
   - Targeted regression tests can seed early stages in seconds via `PatientApiClient` + `IpAdmissionApiClient` and test the UI workflow under focus (e.g., Clinical Discharge or IP Billing).
3. **Dynamic Test Data & Bed Safety:**
   - `TestDataFactory.newSyntheticIpPatient()` generates collision-free names and unique 10-digit mobiles.
   - `IpAdmissionFlow.findFirstVacantBedViaApi(...)` queries `/core/get/vacant/bed/List` dynamically for `VCNT` beds.
   - `@AfterEach` in `IpAdmissionToDischargeE2ETest` runs best-effort bed release cleanup even if an assertion fails mid-journey.
4. **Mutation Safety Guard (`@RequiresMutationAllowance`):**
   - Mutating tests are disabled by default (`allowMutations=false`) so accidental `mvn test` runs never pollute DEV/Staging patient census or lock beds.
