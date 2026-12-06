#  ============================================================================
#  scale-test.ps1  -  Assignment 9, Section 6: repeat the measurement under
#                     different operating conditions (CRM size)
#
#  Grows the CRM to roughly 1,000 / 2,000 / 4,000 / 8,000 / 16,000 leads.
#  At each size it loads the dashboard 3 times to warm up, then 5 more times,
#  and reports the MEDIAN dashboard response time.
#
#  If the dashboard cost grows linearly, doubling the leads roughly doubles
#  the time.  If it grows quadratically (O(n^2)), doubling the leads roughly
#  QUADRUPLES the time.  The "x prev" column shows which one is happening.
#
#  USAGE (start a FRESH SSCRM first so it begins with 7 leads):
#      .\profiling\scale-test.ps1
#  ============================================================================

param(
    [string]$BaseUrl = "http://127.0.0.1:8080",
    [int[]]$Targets = @(1000, 2000, 4000, 8000, 16000)
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$resultsDir  = Join-Path $projectRoot "profiling\results"
New-Item -ItemType Directory -Force -Path $resultsDir | Out-Null

$cookieJar = Join-Path $env:TEMP "sscrm-cookies.txt"
$rowsFile  = Join-Path $env:TEMP "sscrm-import-rows.txt"
$inv       = [System.Globalization.CultureInfo]::InvariantCulture

curl.exe -s -c $cookieJar -o NUL -d "username=demo&password=Abracadabra" "$BaseUrl/login"
$check = curl.exe -s -b $cookieJar -o NUL -w "%{http_code}" "$BaseUrl/"
if ($check -ne "200") { throw "Sign-in failed (dashboard returned $check). Is SSCRM running on $BaseUrl ?" }

$leadCount = 7
$round = 0
$rows = New-Object System.Collections.Generic.List[object]
$prevMs = $null

foreach ($target in $Targets) {

    #  Import batches of 65 leads until the CRM reaches the target size.
    while ($leadCount -lt $target) {
        $round++
        $sb = New-Object System.Text.StringBuilder
        for ($i = 1; $i -le 65; $i++) {
            $value = 1000 + (($round * 65 + $i) * 13) % 150000
            $prob  = ($i * 7) % 100
            [void]$sb.Append("S$round C$i|Co $round-$i|$value|$prob|Qualified`n")
        }
        [System.IO.File]::WriteAllText($rowsFile, $sb.ToString())
        curl.exe -s -b $cookieJar -o NUL --data-urlencode "action=import" --data-urlencode "data@$rowsFile" "$BaseUrl/activity-lab" | Out-Null
        $leadCount += 65
    }

    #  Warm up, then take 5 timed samples and use the median.
    1..3 | ForEach-Object { curl.exe -s -b $cookieJar -o NUL "$BaseUrl/" | Out-Null }
    $samples = 1..5 | ForEach-Object {
        [double]::Parse((curl.exe -s -b $cookieJar -o NUL -w "%{time_total}" "$BaseUrl/"), $inv) * 1000
    }
    $median = ($samples | Sort-Object)[2]
    $growth = if ($prevMs) { "{0:N1}x" -f ($median / $prevMs) } else { "-" }

    $rows.Add([pscustomobject]@{ Leads = $leadCount; DashboardMedianMs = [math]::Round($median, 1); XPrev = $growth })
    Write-Host ("leads={0,6}   dashboard median={1,9:N1} ms   x prev={2}" -f $leadCount, $median, $growth)
    $prevMs = $median
}

$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$csv = Join-Path $resultsDir "scale-test-$stamp.csv"
$rows | Export-Csv -NoTypeInformation -Path $csv
Write-Host ""
Write-Host "Saved to $csv"
