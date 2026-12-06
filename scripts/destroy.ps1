#  ============================================================================
#  destroy.ps1  -  remove one environment completely (container, network, volume)
#
#  The images stay (rollback needs them).  The log volume IS removed, by design.
#
#  USAGE:   .\scripts\destroy.ps1 -Env staging
#  ============================================================================

param([Parameter(Mandatory = $true)][ValidateSet("staging", "prod")][Alias("Env")][string]$Environment)

. "$PSScriptRoot\_common.ps1"

$tag = Get-RunningTag $Environment
if (-not $tag) { throw "Nothing is deployed in $Environment." }

Push-Location $InfraDir
try {
    Invoke-Checked "terraform init" {
        terraform init -input=false -reconfigure `
            "-backend-config=path=$StateDir\default.tfstate" `
            "-backend-config=workspace_dir=$StateDir"
    }
    Invoke-Checked "terraform workspace select" { terraform workspace select $Environment }
    #  Terraform lists what it will remove and asks for "yes".
    Invoke-Checked "terraform destroy" { terraform destroy "-var-file=envs\$Environment.tfvars" "-var=image_tag=$tag" }
    Add-History $Environment $tag "destroyed"
    terraform state list
}
finally { Pop-Location }
