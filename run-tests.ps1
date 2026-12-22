<#
.SYNOPSIS
    Runs MedVista Playwright tests with clean per-run Allure results,
    persistent Allure history/trend tracking, and timestamped single-file HTML reports.

.EXAMPLE
    .\run-tests.ps1                         # Non-mutating suite (6 tests, skips E2E)
    .\run-tests.ps1 -Profile all -OpenReport # ALL 7 tests (6 non-mutating + full IP E2E)
    .\run-tests.ps1 -Profile e2e -OpenReport # Full IP Admission -> Billing -> Discharge E2E only
    .\run-tests.ps1 -Test AuthAndNavigationSmokeTest -Headless:$false
#>
param(
    [ValidateSet('', 'all', 'smoke', 'readonly', 'api', 'rbac', 'e2e')]
    [string]$Profile = '',
    [string]$Test = '',
    [bool]$Headless = $true,
    [switch]$OpenReport
)

$ErrorActionPreference = 'Stop'
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ProjectRoot

$ResultsDir     = Join-Path $ProjectRoot 'target\allure-results'
$ReportDir      = Join-Path $ProjectRoot 'target\allure-report'
$HistoryStage   = Join-Path $ProjectRoot 'target\allure-history-stage'
$ReportsArchive = Join-Path $ProjectRoot 'reports'
$HistoryStore   = Join-Path $ReportsArchive '.allure-history'
$BuildCounter   = Join-Path $ReportsArchive '.build-counter'
$AllureBat      = Join-Path $ProjectRoot '.allure\allure-2.32.0\bin\allure.bat'

New-Item -ItemType Directory -Force -Path $ReportsArchive | Out-Null

# 1. Clean old allure-results so this report contains only the current run
Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $ResultsDir, $ReportDir, $HistoryStage
New-Item -ItemType Directory -Force -Path $ResultsDir | Out-Null

# 2. Restore preserved Allure history/ into target/allure-results/history/
if (Test-Path $HistoryStore) {
    $TargetHistory = Join-Path $ResultsDir 'history'
    New-Item -ItemType Directory -Force -Path $TargetHistory | Out-Null
    Copy-Item -Recurse -Force (Join-Path $HistoryStore '*') $TargetHistory
}

# 3. Increment build counter & write executor.json so Allure Trend charts label each run (#1, #2, ...)
$buildOrder = 1
if (Test-Path $BuildCounter) {
    $prev = (Get-Content $BuildCounter -Raw).Trim()
    if ($prev -match '^\d+$') { $buildOrder = [int]$prev + 1 }
}
Set-Content -Path $BuildCounter -Value $buildOrder -NoNewline

$timestamp = Get-Date -Format 'yyyy-MM-dd_HH-mm-ss'
$reportFileName = "allure-report-$timestamp-run$buildOrder.html"
$executor = @{
    name       = 'Local QA Runner'
    type       = 'local'
    buildOrder = $buildOrder
    buildName  = "Run #$buildOrder ($timestamp)"
    reportName = "MedVista QA Report - Run #$buildOrder"
} | ConvertTo-Json
[System.IO.File]::WriteAllText((Join-Path $ResultsDir 'executor.json'), $executor, [System.Text.UTF8Encoding]::new($false))

# 4. Run Maven tests
$mvnArgs = @('test', "-Dheadless=$($Headless.ToString().ToLower())")
if ($Profile -eq 'all') {
    $mvnArgs += '-DallowMutations=true'
} elseif ($Profile) {
    $mvnArgs += "-P$Profile"
}
if ($Test) { $mvnArgs += "-Dtest=$Test" }

Write-Host ">>> Running: .\mvnw.cmd $($mvnArgs -join ' ')" -ForegroundColor Cyan
$testExit = 0
& .\mvnw.cmd @mvnArgs
$testExit = $LASTEXITCODE

# 5. Generate single-file Allure report (always runs even if a test fails so you get the failure report)
Write-Host ">>> Generating single-file Allure report (Run #$buildOrder)..." -ForegroundColor Cyan
& .\mvnw.cmd allure:report
if ($LASTEXITCODE -ne 0) {
    Write-Error "Allure report generation failed with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}

# 6. Extract & persist updated history/ for future runs (single-file mode embeds history in HTML,
#    so we generate a fast directory stage via the bundled Allure CLI to save history/*.json)
if (Test-Path $AllureBat) {
    & $AllureBat generate $ResultsDir --clean -o $HistoryStage | Out-Null
    $GeneratedHistory = Join-Path $HistoryStage 'history'
    if (Test-Path $GeneratedHistory) {
        Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $HistoryStore
        New-Item -ItemType Directory -Force -Path $HistoryStore | Out-Null
        Copy-Item -Recurse -Force (Join-Path $GeneratedHistory '*') $HistoryStore
    }
    Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $HistoryStage
}

# 7. Archive timestamped single-file HTML report + update reports\latest.html
$SourceHtml  = Join-Path $ReportDir 'index.html'
$ArchiveHtml = Join-Path $ReportsArchive $reportFileName
$LatestHtml  = Join-Path $ReportsArchive 'latest.html'
if (Test-Path $SourceHtml) {
    Copy-Item -Force $SourceHtml $ArchiveHtml
    Copy-Item -Force $SourceHtml $LatestHtml
    Write-Host ""
    Write-Host "============================================================" -ForegroundColor Green
    Write-Host " Run #$buildOrder Report Saved:" -ForegroundColor Green
    Write-Host "   Archived : $ArchiveHtml" -ForegroundColor White
    Write-Host "   Latest   : $LatestHtml" -ForegroundColor White
    Write-Host "   History  : $HistoryStore" -ForegroundColor DarkGray
    Write-Host "============================================================" -ForegroundColor Green
    if ($OpenReport) {
        Start-Process $ArchiveHtml
    }
}

exit $testExit
