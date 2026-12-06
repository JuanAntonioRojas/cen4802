#  ============================================================================
#  _common.ps1  -  small helpers shared by the pipeline scripts
#
#  "Dot-sourced" by the other scripts (  . "$PSScriptRoot\_common.ps1"  ), so these
#  functions and variables become part of whichever script loads them.
#  Written for Windows PowerShell 5.1, the version Jenkins starts with powershell.exe.
#  ============================================================================

$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$InfraDir    = Join-Path $ProjectRoot "infra"

#  Where Terraform keeps the state for staging and prod, and where the release
#  history lives.  Fixed and OUTSIDE the project, so Jenkins and a person at the
#  keyboard share the same environments.  Override with the SSCRM_STATE_DIR variable.
$StateDir = $env:SSCRM_STATE_DIR
if (-not $StateDir) { $StateDir = "C:\sscrm-state" }
New-Item -ItemType Directory -Force -Path $StateDir | Out-Null


#  Runs a program and stops the script if it fails.
#  (PowerShell doesn't stop on its own when an outside program like docker or terraform fails.)
function Invoke-Checked([string]$What, [scriptblock]$Command) {
    & $Command
    if ($LASTEXITCODE -ne 0) { throw "$What failed (exit code $LASTEXITCODE)." }
}


#  Reads one setting (like host_port) from infra\envs\<env>.tfvars,
#  so the port numbers are written down in exactly one place.
function Get-EnvSetting([string]$Environment, [string]$Name) {
    $file = Join-Path $InfraDir "envs\$Environment.tfvars"
    $line = Select-String -Path $file -Pattern "^\s*$Name\s*=\s*`"?([^`"\s]+)`"?" | Select-Object -First 1
    if (-not $line) { throw "$Name not found in $file" }
    return $line.Matches[0].Groups[1].Value
}


#  The release history: one line per event, so a rollback knows what was good before.
#      2026-11-20 14:03:11    b14-a1b2c3d    healthy
function Add-History([string]$Environment, [string]$Tag, [string]$Status) {
    $file = Join-Path $StateDir "releases-$Environment.txt"
    $line = "{0}`t{1}`t{2}" -f (Get-Date -Format "yyyy-MM-dd HH:mm:ss"), $Tag, $Status
    Add-Content -Path $file -Value $line
}

function Get-History([string]$Environment) {
    $file = Join-Path $StateDir "releases-$Environment.txt"
    if (-not (Test-Path $file)) { return @() }
    return @(Get-Content $file | Where-Object { $_ } | ForEach-Object {
        $parts = $_ -split "`t"
        [pscustomobject]@{ Time = $parts[0]; Tag = $parts[1]; Status = $parts[2] }
    })
}


#  Which build is running in an environment right now?  Asked from DOCKER, not from
#  Terraform, so it shows the truth even if someone changed things by hand.
#  (Windows PowerShell 5.1 turns a program's error text into a script-stopping error when it is
#   redirected, so "Continue" is set just for this one call: "no such container" is a normal answer here.)
function Get-RunningTag([string]$Environment) {
    $ErrorActionPreference = "Continue"
    $labels = docker inspect "sscrm-app-$Environment" --format "{{json .Config.Labels}}" 2>$null
    if ($LASTEXITCODE -ne 0 -or -not $labels) { return $null }
    return ($labels | ConvertFrom-Json).'sscrm.version'
}
