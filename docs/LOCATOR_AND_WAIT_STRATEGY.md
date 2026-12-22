# Locator & Waiting Strategy (Angular 17.3.12 + PrimeNG)

## 1. Locator Priority Hierarchy (Based on Live MedVista DOM Audit)
MedVista uses **Angular 17.3.12** reactive forms and **PrimeNG** (`p-table`, `p-dropdown`, `p-dialog`, `p-toast`, `p-autocomplete`) without `data-testid` attributes on controls. All Page Objects follow this strict locator priority:

1. **Form Control / Element ID:** `input#username[formcontrolname='username']`, `input#password[formcontrolname='password']`
2. **Accessible ARIA Role & Label:** `page.getByRole(AriaRole.BUTTON, ...)` / `label[for]`
3. **Placeholder / Visible Heading:** `getByPlaceholder("Enter First Name ")`, `getByText(...)`
4. **PrimeNG Component Containers & Overlays:**
   - Dropdown panels render in document body portals (`.p-dropdown-panel`, `.p-autocomplete-panel`). `PrimeDropdownComponent` opens the trigger, types in `.p-dropdown-filter` if present, clicks `[role='option']` / `li.p-dropdown-item`, and waits for the overlay to hide.
   - Tables use `PrimeTableComponent` scoped to `p-table`, waiting for `.p-datatable-loading-overlay` to detach before inspecting headers or rows.

## 2. Known Live Application Quirks Handled in Framework
- **`Nationality` Dropdown A11y Bug:** Live UI renders accessible name `"[object Object]"` on Nationality; `PrimeDropdownComponent` resolves fields via enclosing label container rather than relying on broken `aria-label` strings.
- **EMAR Search Typo & Backend Typo:** Live UI renders placeholder `"Search Patientss"` on `#/inpatient/emar`, and `/core/get/vacant/bed/List` requires `customerBussinessId` (double `s`).
- **Sidebar Overlay Intercepting Frozen `Action` Columns:** On `Nursing Dashboard`, `Discharge Sign Off`, `Discharge Initiated`, and `Not Settled Bills`, an expanded/hover-triggered left sidebar overlaps left-frozen `Action` buttons. `SidebarMenuComponent.ensureCollapsedAndMovePointerClear()` (automatically invoked by `PrimeTableComponent.clickRowActionButton(...)`) collapses the sidebar and moves the pointer clear before clicking.
- **Multi-Tab Hidden `<p-table>` Nodes:** PrimeNG `<p-tabView>` keeps inactive tab tables hidden in the DOM; `PrimeTableComponent` binds to `p-table:visible`.
- **PrimeNG Overlay vs Dialog & `<span>` Icons:** Profile menu uses `.p-overlaypanel` and `<p-button>` renders `<span class="pi ...">` icons rather than `<i>`; `TopBarComponent` targets `.pi-sign-out` spans and non-dropdown overlay buttons.
- **Angular Lazy-Route Breadcrumb Races:** Topbar breadcrumbs render before lazy chunks finish mounting; Page Objects scope headings to `.layout-content, .layout-main, main` and wait on interactive controls.
- **Background WebSocket Noise:** `vernemq-ws` and `relay/ws` fail intermittently in DEV; `PlaywrightManager` filters those noisy sockets from test failure HTTP diagnostics while still logging real microservice `>= 400` failures.
- **Zero `Thread.sleep()`:** Transitions synchronize via `BasePage.runAndWaitForApi(pathFragment, uiAction)` (`page.waitForResponse(...)`), spinner invisibility, and hash-route URL assertions.
