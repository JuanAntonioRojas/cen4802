#  ============================================================================
#  analyze.ps1  -  Assignment 9: summarize a JFR recording on the command line
#
#  Runs the JDK's "jfr" tool against a recording and saves each view as a text
#  file in profiling\results\<recording name>\, while also printing it.
#
#  USAGE:
#      .\profiling\analyze.ps1 profiling\recordings\sscrm-baseline.jfr
#
#  Open the same .jfr file in JDK Mission Control (JMC) for the graphical views.
#  ============================================================================

param(
    [Parameter(Mandatory = $true)][string]$Recording
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path $Recording)) { throw "Recording not found: $Recording" }

$projectRoot = Split-Path -Parent $PSScriptRoot
$name   = [System.IO.Path]::GetFileNameWithoutExtension($Recording)
$outDir = Join-Path $projectRoot "profiling\results\$name"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

function Save-View([string]$title, [string]$file, [scriptblock]$command) {
    Write-Host ""
    Write-Host "==================== $title ===================="
    & $command | Tee-Object -FilePath (Join-Path $outDir $file)
}

#  What the recording contains (event types and counts, duration).
Save-View "jfr summary" "summary.txt" { jfr summary $Recording }

#  CPU: which Java methods were on top of the stack most often.
Save-View "hot-methods" "hot-methods.txt" { jfr view --width 160 hot-methods $Recording }

#  Memory: which code allocated the most, and which object types.
Save-View "allocation-by-site" "allocation-by-site.txt" { jfr view --width 160 allocation-by-site $Recording }
Save-View "allocation-by-class" "allocation-by-class.txt" { jfr view --width 160 allocation-by-class $Recording }

#  Garbage collection: each collection and the pause statistics.
Save-View "gc" "gc.txt" { jfr view --width 160 gc $Recording }
Save-View "gc-pauses" "gc-pauses.txt" { jfr view --width 160 gc-pauses $Recording }

#  Threads: which threads used the CPU.
Save-View "thread-cpu-load" "thread-cpu-load.txt" { jfr view --width 160 thread-cpu-load $Recording }

#  Source-line detail: the exact method + line number at the top of each CPU sample.
Save-View "top sampled source lines" "top-lines.txt" {
    jfr print --events jdk.ExecutionSample --stack-depth 1 $Recording |
        Select-String -Pattern '^\s+(\S.*line: \d+)' |
        ForEach-Object { $_.Matches[0].Groups[1].Value.Trim() } |
        Group-Object | Sort-Object Count -Descending | Select-Object -First 15 Count, Name |
        Format-Table -AutoSize | Out-String -Width 200
}

#  CPU samples grouped by the SSCRM page (HTTP handler) found lower on each stack.
Save-View "CPU samples by request handler" "samples-by-handler.txt" {
    $counts = @{}
    $handler = $null
    jfr print --events jdk.ExecutionSample --stack-depth 64 $Recording | ForEach-Object {
        if     ($_ -match 'stackTrace = \[')          { $handler = "other" }
        elseif ($_ -match 'Main\$CRMHandler\.handle') { $handler = "GET /  (dashboard)" }
        elseif ($_ -match 'ActivityLab\.handle')      { $handler = "POST /activity-lab  (import)" }
        elseif ($_ -match 'LogPage\.handle')          { $handler = "GET /logs" }
        elseif ($_ -match '^\s*\]\s*$' -and $handler) { $counts[$handler]++; $handler = $null }
    }
    $total = ($counts.Values | Measure-Object -Sum).Sum
    $counts.GetEnumerator() | Sort-Object Value -Descending | ForEach-Object {
        [pscustomobject]@{ Handler = $_.Key; Samples = $_.Value; Percent = "{0:N1}%" -f (100 * $_.Value / $total) }
    } | Format-Table -AutoSize | Out-String -Width 200
}

#  Which threads the CPU samples were taken on.
Save-View "CPU samples by thread" "samples-by-thread.txt" {
    jfr print --events jdk.ExecutionSample --stack-depth 1 $Recording |
        Select-String -Pattern 'sampledThread = "([^"]+)"' |
        ForEach-Object { $_.Matches[0].Groups[1].Value } |
        Group-Object | Sort-Object Count -Descending | Select-Object Count, Name |
        Format-Table -AutoSize | Out-String -Width 200
}

#  Allocation samples grouped by the first SSCRM method on the allocation stack.
Save-View "allocation samples by SSCRM method" "allocation-by-sscrm-method.txt" {
    $counts = @{}
    $frame = $null
    $inStack = $false
    jfr print --events jdk.ObjectAllocationSample --stack-depth 16 $Recording | ForEach-Object {
        if ($_ -match 'stackTrace = \[') { $inStack = $true; $frame = $null }
        elseif ($inStack -and -not $frame -and $_ -match '^\s+((CRMService|BusinessMetrics|DashboardPage|ActivityLab|LogPage|LeadForm|DemoLogin|Lead|Main)\S*\.\w+)\(') { $frame = $Matches[1] }
        elseif ($inStack -and $_ -match '^\s*\]\s*$') { if ($frame) { $counts[$frame]++ }; $inStack = $false }
    }
    $counts.GetEnumerator() | Sort-Object Value -Descending | Select-Object -First 10 |
        ForEach-Object { [pscustomobject]@{ Method = $_.Key; AllocationSamples = $_.Value } } |
        Format-Table -AutoSize | Out-String -Width 200
}

Write-Host ""
Write-Host "Saved all views to $outDir"
