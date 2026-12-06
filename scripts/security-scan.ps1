#  ============================================================================
#  security-scan.ps1  -  scan the image for known vulnerabilities (Trivy)
#
#  Trivy compares every package in the image (the Linux base, the Java runtime,
#  SSCRM's libraries) against public vulnerability databases.
#
#  Two passes:
#      1) REPORT: every HIGH and CRITICAL finding, saved to reports\ for the record.
#      2) GATE:   fails the pipeline if any CRITICAL finding has a fix available.
#                 (--ignore-unfixed: don't block a release over something nobody can fix yet.)
#
#  Trivy runs as a container, so nothing is installed.  The version is PINNED:
#  in March 2026 attackers published poisoned Trivy releases (0.69.4 to 0.69.6)
#  and rewrote the trivy-action tags.  0.69.3 is a known-safe version.
#  A security tool is part of the supply chain too.
#
#  USAGE:
#      .\scripts\security-scan.ps1 -Tag b14-a1b2c3d
#  ============================================================================

param([Parameter(Mandatory = $true)][string]$Tag)

. "$PSScriptRoot\_common.ps1"

$trivy   = "aquasec/trivy:0.69.3"
$image   = "sscrm:$Tag"
$reports = Join-Path $ProjectRoot "reports"
New-Item -ItemType Directory -Force -Path $reports | Out-Null

#  Trivy reads the image straight from Docker Desktop through the Docker socket,
#  keeps its vulnerability database in a volume so later scans are fast, and
#  writes the report into the project's reports\ folder.
$common = @("run", "--rm",
            "-v", "//var/run/docker.sock:/var/run/docker.sock",
            "-v", "sscrm-trivy-cache:/root/.cache/",
            "-v", "${reports}:/reports",
            $trivy, "image", "--scanners", "vuln", "--no-progress")

Write-Host "==== 1) Report: HIGH and CRITICAL findings in $image ===="
$reportName = "trivy-$Tag.txt"
Invoke-Checked "Trivy report" { docker @common --severity "HIGH,CRITICAL" --exit-code 0 --output "/reports/$reportName" $image }
Get-Content (Join-Path $reports $reportName)

Write-Host "`n==== 2) Gate: any CRITICAL finding that has a fix? ===="
docker @common --severity "CRITICAL" --ignore-unfixed --exit-code 1 --quiet $image
if ($LASTEXITCODE -ne 0) {
    throw "Security gate FAILED: $image has fixable CRITICAL vulnerabilities. See reports\$reportName"
}
Write-Host "Security gate PASSED: no fixable CRITICAL vulnerabilities. Full report: reports\$reportName"
