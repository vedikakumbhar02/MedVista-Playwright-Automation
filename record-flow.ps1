<#
.SYNOPSIS
    Records MedVista UI flows using Playwright Java Codegen with per-role storageState reuse.

.DESCRIPTION
    Supports multi-login recording by saving each role's browser session (storageState)
    under target\recordings\auth\ and recording each role's flow segment into
    target\recordings\flows\recorded-<FlowName>-<Role>.java.

.EXAMPLE
    # Step 1: Save login session once per role (log in manually, then close browser)
    .\record-flow.ps1 -Role doctor -SaveAuth
    .\record-flow.ps1 -Role pharmacy -SaveAuth

.EXAMPLE
    # Step 2: Record each role's segment using its saved session
    .\record-flow.ps1 -Role doctor -FlowName 01-order-medication
    .\record-flow.ps1 -Role pharmacy -FlowName 02-dispense-medication

.EXAMPLE
    # Record without loading saved auth (starts on login page)
    .\record-flow.ps1 -Role pharmacy -FlowName pharmacy-fresh -FreshLogin
#>
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('admin', 'doctor', 'nurse', 'pharmacy', 'frontdesk', 'billing', 'lab_tech')]
    [string]$Role,

    [string]$FlowName = 'flow',

    [switch]$SaveAuth,

    [switch]$FreshLogin,

    [string]$BaseUrl = 'https://utkal-dev.medvistaglobal.com'
)

$ErrorActionPreference = 'Stop'
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ProjectRoot

$AuthDir  = Join-Path $ProjectRoot 'target\recordings\auth'
$FlowsDir = Join-Path $ProjectRoot 'target\recordings\flows'
New-Item -ItemType Directory -Force -Path $AuthDir, $FlowsDir | Out-Null

$AuthFile = Join-Path $AuthDir "auth-$Role.json"

if ($SaveAuth) {
    $LoginUrl = "$BaseUrl/#/auth/login"
    Write-Host ""
    Write-Host ">>> Saving auth session for role '$Role'" -ForegroundColor Cyan
    Write-Host "    1. Log in as '$Role' in the browser that opens." -ForegroundColor White
    Write-Host "    2. Once on the Home screen, close the browser window to save session." -ForegroundColor White
    Write-Host "    Auth file: $AuthFile" -ForegroundColor DarkGray
    Write-Host ""

    & .\mvnw.cmd exec:java -e `
        "-Dexec.mainClass=com.microsoft.playwright.CLI" `
        "-Dexec.args=codegen --save-storage=`"$AuthFile`" `"$LoginUrl`""

    if (Test-Path $AuthFile) {
        Write-Host "Saved auth state to: $AuthFile" -ForegroundColor Green
    }
    exit $LASTEXITCODE
}

$SafeFlowName = ($FlowName -replace '[^a-zA-Z0-9_-]', '-')
$OutputFile   = Join-Path $FlowsDir "recorded-$SafeFlowName-$Role.java"

if (-not $FreshLogin -and -not (Test-Path $AuthFile)) {
    Write-Host "No saved auth found for role '$Role' at $AuthFile." -ForegroundColor Yellow
    Write-Host "Run this first to save the login session:" -ForegroundColor Yellow
    Write-Host "  .\record-flow.ps1 -Role $Role -SaveAuth" -ForegroundColor White
    Write-Host "Or pass -FreshLogin to start from the login screen." -ForegroundColor DarkGray
    exit 1
}

$CodegenArgs = @('codegen', '--target=java', "--output=`"$OutputFile`"")
if ($FreshLogin) {
    $StartUrl = "$BaseUrl/#/auth/login"
} else {
    $CodegenArgs += "--load-storage=`"$AuthFile`""
    $StartUrl = "$BaseUrl/#/home"
}
$CodegenArgs += "`"$StartUrl`""
$ArgsString = $CodegenArgs -join ' '

Write-Host ""
Write-Host ">>> Recording flow '$SafeFlowName' as role '$Role'" -ForegroundColor Cyan
Write-Host "    Output Java file: $OutputFile" -ForegroundColor Green
Write-Host "    Close the browser/Inspector when finished to save the recording." -ForegroundColor White
Write-Host ""

& .\mvnw.cmd exec:java -e `
    "-Dexec.mainClass=com.microsoft.playwright.CLI" `
    "-Dexec.args=$ArgsString"

if (Test-Path $OutputFile) {
    Write-Host ""
    Write-Host "============================================================" -ForegroundColor Green
    Write-Host " Recording saved to:" -ForegroundColor Green
    Write-Host "   $OutputFile" -ForegroundColor White
    Write-Host "============================================================" -ForegroundColor Green
}
exit $LASTEXITCODE
