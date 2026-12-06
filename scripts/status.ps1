#  ============================================================================
#  status.ps1  -  one screen: what is running where, and is it healthy?
#
#  Asks DOCKER (not Terraform) what exists, and asks each app for its /health,
#  then shows the latest entries of each environment's release history.
#
#  USAGE:   .\scripts\status.ps1
#  ============================================================================

. "$PSScriptRoot\_common.ps1"
$ErrorActionPreference = "Continue"      #  A missing environment is a normal answer here, not an error.

foreach ($environment in @("staging", "prod")) {
    $port = Get-EnvSetting $environment "host_port"
    $jmx  = Get-EnvSetting $environment "jmx_port"
    Write-Host ""
    Write-Host "==================== $($environment.ToUpper())  (app :$port, JMX :$jmx) ===================="

    docker ps -a --filter "label=project=sscrm-$environment" --format "table {{.Names}}`t{{.Image}}`t{{.Status}}`t{{.Ports}}"
    $tag = Get-RunningTag $environment
    if (-not $tag) { Write-Host "(not deployed)"; continue }

    $body = curl.exe -s --max-time 3 "http://127.0.0.1:$port/health"
    if ($body) {
        $h = $body | ConvertFrom-Json
        Write-Host ("health:  {0}   version: {1}   up {2}s   leads: {3}   heap: {4}/{5} MB" -f `
            $h.status, $h.version, $h.uptimeSeconds, $h.leads, $h.heapUsedMb, $h.heapMaxMb)
    } else {
        Write-Host "health:  NO ANSWER on port $port"
    }

    $memory = docker inspect "sscrm-app-$environment" --format "{{.HostConfig.Memory}} {{.HostConfig.MemorySwap}}"
    $parts = "$memory".Split(" ")
    if ($parts.Count -eq 2) { Write-Host ("limits:  memory {0} MB, memory+swap {1} MB" -f ([int64]$parts[0] / 1MB), ([int64]$parts[1] / 1MB)) }

    Write-Host "history (newest last):"
    Get-History $environment | Select-Object -Last 5 | Format-Table -HideTableHeaders | Out-String | Write-Host
}
