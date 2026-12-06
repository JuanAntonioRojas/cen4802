#  ============================================================================
#  build-image.ps1  -  build the SSCRM container image ONCE, with its version inside
#
#  The Dockerfile compiles SSCRM and runs the unit tests inside the build, then
#  bakes the tag into the image (SSCRM_VERSION), so /health and the dashboard
#  badge always say which build is running.
#
#  USAGE (from the project folder):
#      .\scripts\build-image.ps1 -Tag b14-a1b2c3d
#  ============================================================================

param([Parameter(Mandatory = $true)][string]$Tag)

. "$PSScriptRoot\_common.ps1"

Push-Location $ProjectRoot
try {
    Invoke-Checked "docker build" { docker build --build-arg "SSCRM_VERSION=$Tag" -t "sscrm:$Tag" . }
    Write-Host "Built image sscrm:$Tag"
    docker image ls "sscrm:$Tag" --format "table {{.Repository}}:{{.Tag}}`t{{.ID}}`t{{.Size}}"
}
finally { Pop-Location }
