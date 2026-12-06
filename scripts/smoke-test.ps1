#  ============================================================================
#  smoke-test.ps1  -  is the release that was just deployed actually working?
#
#  "Smoke test" = a quick check that nothing is on fire, not a full test suite.
#      1) /health answers 200 with status UP           (the app's own self-check)
#      2) /health reports the version we just deployed (the RIGHT build is running)
#      3) sign in and load the dashboard: 200           (what a real user would do)
#
#  Records the result in the release history ("healthy" or "failed"), so a later
#  rollback knows which builds were good.  Exit code 1 = failed (stops the pipeline).
#
#  USAGE:
#      .\scripts\smoke-test.ps1 -Env staging -ExpectVersion b14-a1b2c3d
#  ============================================================================

param(
    [Parameter(Mandatory = $true)][ValidateSet("staging", "prod")][Alias("Env")][string]$Environment,
    [string]$ExpectVersion = "",
    [int]$Attempts = 30
)

. "$PSScriptRoot\_common.ps1"

$port = Get-EnvSetting $Environment "host_port"
$base = "http://127.0.0.1:$port"
$tag  = $ExpectVersion
if (-not $tag) { $tag = Get-RunningTag $Environment }

function Fail([string]$Reason) {
    Write-Host "SMOKE TEST FAILED ($Environment): $Reason"
    Write-Host "---- last lines of the container's output ----"
    docker logs --tail 30 "sscrm-app-$Environment"
    Add-History $Environment $tag "failed"
    exit 1
}

#  ---- 1) and 2): wait for /health (the JVM needs a few seconds to start) ----
$health = $null
for ($i = 1; $i -le $Attempts; $i++) {
    Start-Sleep -Seconds 2
    $body = curl.exe -s --max-time 3 "$base/health"
    if ($body) {
        try { $health = $body | ConvertFrom-Json } catch { $health = $null }
        if ($health -and $health.status -eq "UP") { break }
        if ($health -and $health.status -eq "DOWN") { Fail "/health says DOWN: $($health.detail)" }
    }
    Write-Host "Waiting for SSCRM $Environment on $base (attempt $i of $Attempts)..."
}

if (-not $health -or $health.status -ne "UP") { Fail "no healthy answer from $base/health" }
Write-Host "OK  /health: status=$($health.status) version=$($health.version) environment=$($health.environment) heap=$($health.heapUsedMb)/$($health.heapMaxMb) MB"

if ($ExpectVersion -and $health.version -ne $ExpectVersion) {
    Fail "expected version $ExpectVersion but $Environment is running $($health.version)"
}
if ($health.environment -ne $Environment) { Fail "container says environment '$($health.environment)', expected '$Environment'" }

#  ---- 3): sign in and load the dashboard, like a user ----
$cookies = Join-Path $env:TEMP "sscrm-smoke-$Environment.txt"
curl.exe -s -o NUL -c $cookies -d "username=demo&password=Abracadabra" "$base/login"
$code = curl.exe -s -o NUL -w "%{http_code}" -b $cookies "$base/"
Remove-Item $cookies -ErrorAction SilentlyContinue
if ($code -ne "200") { Fail "dashboard returned HTTP $code after sign-in" }
Write-Host "OK  sign in + dashboard: HTTP 200"

Add-History $Environment $health.version "healthy"
Write-Host "SMOKE TEST PASSED ($Environment, $($health.version))"
