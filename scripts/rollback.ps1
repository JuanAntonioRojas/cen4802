#  ============================================================================
#  rollback.ps1  -  put the last GOOD build back into an environment
#
#  A rollback here is not special magic: it is a normal deploy of an OLDER tag.
#  That only works because every build is a separate, tagged image that is
#  never overwritten.  The old image is still on the machine, so going back
#  takes seconds and needs no rebuild.  The log volume is untouched.
#
#  Which build is "the last good one"?
#      The release history (written by smoke-test.ps1) lists every build that passed.
#      This script picks the newest "healthy" build that is NOT the one running now.
#      Or name one yourself with -Tag.
#
#  USAGE:
#      .\scripts\rollback.ps1 -Env prod                  # back to the previous healthy build
#      .\scripts\rollback.ps1 -Env prod -Tag b12-9f8e7d6  # back to a specific build
#  ============================================================================

param(
    [Parameter(Mandatory = $true)][ValidateSet("staging", "prod")][Alias("Env")][string]$Environment,
    [string]$Tag = ""
)

. "$PSScriptRoot\_common.ps1"

$current = Get-RunningTag $Environment
Write-Host "==== Rollback $Environment (running now: $current) ===="

if (-not $Tag) {
    $history  = Get-History $Environment
    #  A build we already rolled AWAY from is never a rollback target, so two rollbacks in a row
    #  keep going back in time instead of bouncing between the same two builds.
    $rejected = @($history | Where-Object { $_.Status -eq "rolled-back-from" } | ForEach-Object { $_.Tag })
    $healthy  = @($history | Where-Object { $_.Status -eq "healthy" -and $_.Tag -ne $current -and $rejected -notcontains $_.Tag })
    if ($healthy.Count -eq 0) {
        throw "No earlier healthy build of $Environment in the history ($StateDir\releases-$Environment.txt). Use -Tag to choose one."
    }
    $Tag = $healthy[-1].Tag          #  [-1] = the LAST item = the newest one.
}

#  The old image must still exist locally (images are never deleted by the pipeline).
docker image inspect "sscrm:$Tag" --format "{{.Id}}" | Out-Null
if ($LASTEXITCODE -ne 0) { throw "Image sscrm:$Tag is not on this machine, so it can't be rolled back to." }

Write-Host "Rolling $Environment back: $current -> $Tag"
Add-History $Environment $current "rolled-back-from"

& "$PSScriptRoot\deploy.ps1" -Environment $Environment -Tag $Tag
& "$PSScriptRoot\smoke-test.ps1" -Environment $Environment -ExpectVersion $Tag
if ($LASTEXITCODE -ne 0) { throw "The rollback target $Tag did not pass the smoke test either." }

Write-Host "ROLLBACK COMPLETE: $Environment is running $Tag again."
