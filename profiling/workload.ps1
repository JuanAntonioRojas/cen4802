#  ============================================================================
#  workload.ps1  -  Assignment 9: generate realistic SSCRM activity
#
#  Signs in as the demo user, then repeats one "round" of normal CRM use:
#      1) POST /activity-lab   import 65 new leads (the Activity Lab maximum)
#      2) GET  /               load the dashboard (metrics, Needs Action, funnel)
#      3) GET  /logs           every 5th round, open the log viewer
#
#  Each round grows the CRM by 65 leads, so the run shows how request cost
#  changes as the data grows.  Response times are printed and saved to CSV.
#
#  USAGE (SSCRM must already be running, e.g. via run-profiled.ps1):
#      .\profiling\workload.ps1                 # 150 rounds  (~9,750 leads)
#      .\profiling\workload.ps1 -Rounds 40
#
#  Uses curl.exe, which is included with Windows 10/11.
#  ============================================================================

param(
    [int]$Rounds = 150,
    [string]$BaseUrl = "http://127.0.0.1:8080"
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$resultsDir  = Join-Path $projectRoot "profiling\results"
New-Item -ItemType Directory -Force -Path $resultsDir | Out-Null

$cookieJar = Join-Path $env:TEMP "sscrm-cookies.txt"
$rowsFile  = Join-Path $env:TEMP "sscrm-import-rows.txt"
$stages    = @("New Lead", "Contacted", "Qualified", "Proposal Sent", "Negotiation")
$inv       = [System.Globalization.CultureInfo]::InvariantCulture

#  --- Sign in (the session cookie is saved in the cookie jar) ----------------
curl.exe -s -c $cookieJar -o NUL -d "username=demo&password=Abracadabra" "$BaseUrl/login"
$check = curl.exe -s -b $cookieJar -o NUL -w "%{http_code}" "$BaseUrl/"
if ($check -ne "200") { throw "Sign-in failed (dashboard returned $check). Is SSCRM running on $BaseUrl ?" }
Write-Host "Signed in. Running $Rounds rounds against $BaseUrl ..."

$results = New-Object System.Collections.Generic.List[object]
$leadCount = 7          #  SSCRM starts with 7 sample leads.

for ($r = 1; $r -le $Rounds; $r++) {

    #  Build 65 import rows:  Name|Company|Value|Probability%|Stage
    $sb = New-Object System.Text.StringBuilder
    for ($i = 1; $i -le 65; $i++) {
        $value = 1000 + (($r * 65 + $i) * 13) % 150000
        $prob  = ($i * 7) % 100
        $stage = $stages[$i % 5]
        [void]$sb.Append("Load R$r Contact $i|Load Co $r-$i|$value|$prob|$stage`n")
    }
    [System.IO.File]::WriteAllText($rowsFile, $sb.ToString())

    #  1) Import (curl URL-encodes the file contents as the "data" field)
    $imp = curl.exe -s -b $cookieJar -o NUL -w "%{http_code} %{time_total}" `
        --data-urlencode "action=import" --data-urlencode "data@$rowsFile" "$BaseUrl/activity-lab"
    $leadCount += 65
    $p = $imp.Split(" ")
    $results.Add([pscustomobject]@{ Round = $r; Leads = $leadCount; Request = "POST /activity-lab"; Status = $p[0]; Ms = [math]::Round([double]::Parse($p[1], $inv) * 1000, 1) })

    #  2) Dashboard
    $dash = curl.exe -s -b $cookieJar -o NUL -w "%{http_code} %{time_total}" "$BaseUrl/"
    $p = $dash.Split(" ")
    $results.Add([pscustomobject]@{ Round = $r; Leads = $leadCount; Request = "GET /"; Status = $p[0]; Ms = [math]::Round([double]::Parse($p[1], $inv) * 1000, 1) })

    #  3) Log viewer every 5th round
    if ($r % 5 -eq 0) {
        $logs = curl.exe -s -b $cookieJar -o NUL -w "%{http_code} %{time_total}" "$BaseUrl/logs"
        $p = $logs.Split(" ")
        $results.Add([pscustomobject]@{ Round = $r; Leads = $leadCount; Request = "GET /logs"; Status = $p[0]; Ms = [math]::Round([double]::Parse($p[1], $inv) * 1000, 1) })
    }

    if ($r % 10 -eq 0) {
        $last = $results | Where-Object { $_.Round -eq $r -and $_.Request -eq "GET /" }
        Write-Host ("Round {0,4}  leads={1,6}  dashboard={2,8} ms" -f $r, $leadCount, $last.Ms)
    }
}

$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$csv = Join-Path $resultsDir "workload-$stamp.csv"
$results | Export-Csv -NoTypeInformation -Path $csv

$bad = @($results | Where-Object { $_.Status -ne "200" })
Write-Host ""
Write-Host "Done. $($results.Count) requests, $($bad.Count) non-200 responses. Final lead count: $leadCount"
Write-Host "Per-request timings saved to $csv"
