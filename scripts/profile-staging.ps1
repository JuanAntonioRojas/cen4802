#  ============================================================================
#  profile-staging.ps1  -  profile the build that is in STAGING (Assignment 9, in the pipeline)
#
#  Staging runs with Java Flight Recorder always on (enable_profiling = true in
#  envs\staging.tfvars).  This script:
#      1) runs the Assignment 9 workload against staging (port 8081)
#      2) stops the staging container, so JFR writes its recording to the volume
#      3) copies the recording out, and starts staging again
#      4) summarizes it with the Assignment 9 analyze.ps1
#  Open the .jfr file in JDK Mission Control for the graphs.
#
#  (Live alternative: connect JDK Mission Control to JMX on 127.0.0.1:9011 and
#   dump the "sscrm" recording from there, without stopping anything.)
#
#  USAGE:   .\scripts\profile-staging.ps1 -Rounds 40
#  ============================================================================

param([int]$Rounds = 40)

. "$PSScriptRoot\_common.ps1"

$port      = Get-EnvSetting "staging" "host_port"
$container = "sscrm-app-staging"
$tag       = Get-RunningTag "staging"
if (-not $tag) { throw "Staging is not deployed." }

Write-Host "==== 1) Workload: $Rounds rounds against staging ($tag) ===="
& (Join-Path $ProjectRoot "profiling\workload.ps1") -Rounds $Rounds -BaseUrl "http://127.0.0.1:$port"

Write-Host "`n==== 2) Stop staging so JFR writes the recording ===="
Invoke-Checked "docker stop" { docker stop -t 30 $container }

$recordings = Join-Path $ProjectRoot "profiling\recordings"
New-Item -ItemType Directory -Force -Path $recordings | Out-Null
$file = Join-Path $recordings "sscrm-staging-$tag.jfr"

Write-Host "`n==== 3) Copy the recording out, start staging again ===="
Invoke-Checked "docker cp" { docker cp "${container}:/app/data/sscrm-staging.jfr" $file }
Invoke-Checked "docker start" { docker start $container }
Write-Host "Saved $file"

Write-Host "`n==== 4) Summary ===="
& (Join-Path $ProjectRoot "profiling\analyze.ps1") $file
