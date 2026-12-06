#  ============================================================================
#  deploy.ps1  -  deploy one build to one environment with Terraform
#
#  The same three steps every time, for staging or prod:
#      1) terraform init       connect to the shared state folder
#      2) workspace select     pick the environment's own state ("staging" or "prod")
#      3) terraform apply      make Docker match the config + this image tag
#
#  USAGE (from the project folder):
#      .\scripts\deploy.ps1 -Env staging -Tag b14-a1b2c3d
#      .\scripts\deploy.ps1 -Env prod    -Tag b14-a1b2c3d -PlanOnly     # just show what WOULD change
#  ============================================================================

param(
    [Parameter(Mandatory = $true)][ValidateSet("staging", "prod")][Alias("Env")][string]$Environment,
    [Parameter(Mandatory = $true)][string]$Tag,
    [switch]$PlanOnly
)

. "$PSScriptRoot\_common.ps1"

Push-Location $InfraDir
try {
    Write-Host "==== Terraform: $Environment <- sscrm:$Tag   (state folder: $StateDir) ===="

    Invoke-Checked "terraform init" {
        terraform init -input=false -reconfigure `
            "-backend-config=path=$StateDir\default.tfstate" `
            "-backend-config=workspace_dir=$StateDir"
    }

    #  -or-create: the very first deploy to an environment creates its workspace.
    Invoke-Checked "terraform workspace select" { terraform workspace select -or-create $Environment }

    $vars = @("-input=false", "-var-file=envs\$Environment.tfvars", "-var=image_tag=$Tag")

    if ($PlanOnly) {
        Invoke-Checked "terraform plan" { terraform plan @vars }
        return
    }

    $before = Get-RunningTag $Environment
    Invoke-Checked "terraform apply" { terraform apply -auto-approve @vars }
    Add-History $Environment $Tag "deployed"

    Write-Host ""
    Write-Host "Deployed $Environment : $before -> $Tag"
    terraform output
}
finally { Pop-Location }
