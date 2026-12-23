# Contributing & Team Git Workflow — MedVista Playwright Automation

This repository is the **single centralized Playwright Java automation project** for the MedVista QA team. Every teammate works in this **same repository** using feature branches and Pull Requests. Do **not** create separate repositories per teammate or module.

---

## 1. Branching Strategy

| Branch | Purpose | Rules |
|---|---|---|
| `main` | Stable, approved automation code (used for release/CI runs) | **No direct pushes.** Merge only from `develop` via approved Pull Request. |
| `develop` | Common integration branch combining all teammates' work | **No direct pushes.** Merge from `feature/*` branches via Pull Request. |
| `feature/tejraj` | Tejraj's development branch | Created from `develop` |
| `feature/krishnakant` | Krishnakant's development branch | Created from `develop` |
| `feature/<teammate-name>` | Any other teammate's development branch (or `feature/<module-name>`) | Created from `develop` |

---

## 2. Teammate Onboarding & Daily Git Workflow

### A. Initial Setup (One-Time on Your Windows Machine)
```powershell
git clone https://github.com/vedikakumbhar1002/MedVista-Playwright-Automation.git
cd MedVista-Playwright-Automation

# Create your local credentials file (gitignored - NEVER commit .env)
Copy-Item .env.example .env
# Open .env and enter your QA test credentials (MEDVISTA_ADMIN_USER/PASS, etc.)

# Install Playwright Chromium browser (one-time)
.\mvnw.cmd test-compile exec:java -e "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=install chromium"
```

### B. Get Latest Integration Code & Create Your Branch
```powershell
git checkout develop
git pull origin develop
git checkout -b feature/krishnakant
```
*(Replace `krishnakant` with your own name, e.g., `feature/tejraj` or `feature/<teammate-name>`.)*

### C. Add Your Automation Scripts & Verify Locally
1. Place new TestNG module tests under `src/test/java/com/medvista/qa/tests/modules/<module>/` (e.g., `registration`, `opd`, `admission`, `insurance`, `nursing`, `pharmacy`, `clinical`, `billing`, `discharge`).
2. Extend `TestNgBaseTest` and reuse existing shared components (`PlaywrightManager`, `RoleSessionManager`, `AuthFlow`, `PrimeDropdownComponent`, `ApiClient`, Page Objects, `TestDataFactory`).
3. Run compilation and your suite before committing:
   ```powershell
   .\mvnw.cmd test-compile
   .\mvnw.cmd test -Ptestng "-DsuiteXmlFile=src/test/resources/suites/smoke.xml" -Denv=qa -Dheadless=true
   ```

### D. Commit & Push Your Changes
```powershell
git status
# Verify .env, target/, test-output/, reports/ are NOT listed!
git add .
git commit -m "feat(<module>): add automation scripts for <scenario>"
git push -u origin feature/krishnakant
```

### E. Open a Pull Request (PR) into `develop`
1. Open the repository on GitHub → Click **Compare & pull request**.
2. Set **base:** `develop` ← **compare:** `feature/<teammate-name>`.
3. Request review from the repository owner / QA Lead.
4. Once approved and checks pass, click **Merge pull request**.
5. Periodically, the QA Lead opens a PR from `develop` → `main` to release stable code.

### F. Pull Teammates' Latest Updates Later
```powershell
git checkout develop
git pull origin develop
```

### G. Update Your Existing Feature Branch Safely (Before Opening a PR)
```powershell
git checkout develop
git pull origin develop
git checkout feature/krishnakant
git merge develop
# Verify tests still compile & pass, then push:
.\mvnw.cmd test-compile
git push origin feature/krishnakant
```

---

## 3. Conflict Prevention Guidelines

Follow these rules to avoid overwriting teammates' work or breaking shared suites:

1. **No duplicate test classes or package names:** Always place module scripts inside your assigned module package (`com.medvista.qa.tests.modules.<module>`) with descriptive unique class names (e.g., `OpdConsultationBookingTest.java`, not `Test1.java`).
2. **Coordinate shared file edits:** Avoid editing `pom.xml`, `framework.yml`, `dev.yml`/`qa.yml`, `BasePage.java`, or `PlaywrightManager.java` without notifying the team first.
3. **Never duplicate test data or hardcode real patients:** Use `TestDataFactory` for synthetic patients and add new scenario fixtures under `src/test/resources/testdata/<module>-defaults.json`.
4. **Never commit generated files or secrets:** `.env`, `target/`, `test-output/`, `reports/`, `storage-state/`, `traces/`, `videos/`, and screenshots are excluded in `.gitignore`. Never use `git add -f`.
5. **Never force-push (`git push --force`)** on `main`, `develop`, or any shared branch.

---

## 4. Resolving Git Merge Conflicts

If `git merge develop` reports a conflict:
1. Run `git status` to see the conflicted file(s) (`both modified:`).
2. Open each conflicted file in VS Code / IntelliJ and look for markers:
   ```text
   <<<<<<< HEAD
   (your branch changes)
   =======
   (incoming develop changes)
   >>>>>>> develop
   ```
3. Keep both teammates' intended changes (do not blindly delete a teammate's code) and remove all `<<<<<<<`, `=======`, `>>>>>>>` markers.
4. Verify the project compiles cleanly:
   ```powershell
   .\mvnw.cmd test-compile
   ```
5. Complete the merge and push:
   ```powershell
   git add <resolved-file>
   git commit -m "chore: resolve merge conflict with develop"
   git push origin feature/<teammate-name>
   ```
