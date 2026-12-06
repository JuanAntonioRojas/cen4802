#  ============================================================================
#  run-profiled.ps1  -  Assignment 9: start SSCRM with Java Flight Recorder (JFR)
#
#  Builds the project, then starts SSCRM with a JFR recording attached from the
#  first instruction.  JFR is part of the JDK, so nothing extra is installed.
#
#  USAGE (from the project folder, in PowerShell):
#      .\profiling\run-profiled.ps1                      # baseline recording
#      .\profiling\run-profiled.ps1 -Name callstack -ShowInlinedFrames
#
#  -Name               names the recording: profiling\recordings\sscrm-<Name>.jfr
#  -ShowInlinedFrames  tells the JIT compiler NOT to inline the sort methods, so
#                      they appear as their own frames in the profile (used for
#                      the Section 6 follow-up investigation).
#
#  The recording is written when the JVM exits (dumponexit=true).  To save it
#  while the app is still running, use:   jcmd <pid> JFR.dump name=sscrm
#  ============================================================================

param(
    [string]$Name = "baseline",
    [switch]$ShowInlinedFrames
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location $projectRoot

New-Item -ItemType Directory -Force -Path "profiling\recordings" | Out-Null

Write-Host "Building SSCRM (mvn clean package)..."
mvn -q clean package
if ($LASTEXITCODE -ne 0) { throw "Maven build failed." }

$recording = "profiling\recordings\sscrm-$Name.jfr"

#  settings=profile  = JFR's more detailed preset (method samples every ~10-20 ms,
#                      allocation samples, GC phases, thread activity).
#  name=sscrm        = lets jcmd refer to this recording by name.
$jvmArgs = @(
    "-XX:StartFlightRecording=name=sscrm,filename=$recording,settings=profile,dumponexit=true"
)

if ($ShowInlinedFrames) {
    $jvmArgs += "-XX:CompileCommand=quiet"
    $jvmArgs += "-XX:CompileCommand=dontinline,CRMService::sortActionItems"
    $jvmArgs += "-XX:CompileCommand=dontinline,CRMService::shouldComeFirst"
}

Write-Host ""
Write-Host "JVM options:  $($jvmArgs -join ' ')"
Write-Host "Recording  -> $recording"
Write-Host "In a SECOND terminal:  jcmd   (find the PID for 'Main'),  then  jcmd <pid> JFR.check"
Write-Host "Press Ctrl+C here to stop SSCRM; the recording is written on exit."
Write-Host ""

& java @jvmArgs -cp target/classes Main
