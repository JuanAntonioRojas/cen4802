# =============================================================================
# main.tf - the infrastructure ONE copy of SSCRM runs on (staging OR prod)
#
# The same file describes both environments.  What differs is:
#   - the workspace   (terraform workspace select staging | prod)
#   - the settings    (envs/staging.tfvars | envs/prod.tfvars)
#   - the image tag   (-var image_tag=..., passed by the pipeline)
#
# Three resources per environment, all managed by Terraform:
#   docker_network.sscrm     a private bridge network
#   docker_volume.logs       persistent storage for sscrm.log (and JFR recordings)
#   docker_container.sscrm   the running app
#
# What changed since Assignment 10:
#   Terraform no longer BUILDS the image.  The pipeline builds it once, tests it,
#   scans it, and tags it (sscrm:b14-a1b2c3d).  Terraform only DEPLOYS a tag that
#   already exists.  That's how the exact same image goes to staging, then prod,
#   and how a rollback is just "deploy the previous tag".
# =============================================================================

locals {
  # One label on everything, so `docker ps --filter label=...` finds exactly
  # these resources and nothing else on the machine.
  project_label = "sscrm-${var.environment}"

  # JMX lets monitoring tools (TaskMonitor, JConsole, JDK Mission Control) read the
  # JVM's gauges from outside the container.  The port inside and outside must be the
  # same number, and the address 127.0.0.1, or the JMX connection can't come back.
  jmx_options = [
    "-Dcom.sun.management.jmxremote",
    "-Dcom.sun.management.jmxremote.port=${var.jmx_port}",
    "-Dcom.sun.management.jmxremote.rmi.port=${var.jmx_port}",
    "-Dcom.sun.management.jmxremote.local.only=false",
    "-Dcom.sun.management.jmxremote.authenticate=false",
    "-Dcom.sun.management.jmxremote.ssl=false",
    "-Djava.rmi.server.hostname=127.0.0.1",
  ]

  # Staging only: Java Flight Recorder keeps the last 30 minutes of profiling data and
  # writes it to the volume when the container stops (scripts/profile-staging.ps1).
  jfr_options = var.enable_profiling ? [
    "-XX:StartFlightRecording=name=sscrm,settings=profile,maxage=30m,dumponexit=true,filename=/app/data/sscrm-${var.environment}.jfr",
  ] : []
}


# ---- The image: built by the pipeline, only LOOKED UP here --------------------
# A data source reads something that already exists, without managing it.
# If the tag was never built, plan stops right here with "did not find docker image".
data "docker_image" "app" {
  name = "sscrm:${var.image_tag}"
}


# ---- Network -----------------------------------------------------------------
resource "docker_network" "sscrm" {
  name   = "sscrm-net-${var.environment}"
  driver = "bridge"

  labels {
    label = "project"
    value = local.project_label
  }
}


# ---- Volume: keeps sscrm.log when the container is replaced -------------------
resource "docker_volume" "logs" {
  name = "sscrm-logs-${var.environment}"

  labels {
    label = "project"
    value = local.project_label
  }
}


# ---- Container: the running SSCRM application --------------------------------
resource "docker_container" "sscrm" {
  name    = "sscrm-app-${var.environment}"
  image   = data.docker_image.app.id
  restart = "unless-stopped"

  # Docker's default swap is double the memory.  Writing it down keeps the plan clean
  # (the memory_swap drift from Assignment 10).
  memory      = var.memory_mb
  memory_swap = var.memory_mb * 2

  # SSCRM reads these at startup (see Main.setting, HttpUtil and HealthPage).
  env = [
    "SSCRM_BIND_ADDRESS=0.0.0.0",
    "SSCRM_PORT=8080",
    "SSCRM_LOG_LEVEL=${var.log_level}",
    "SSCRM_TRUST_PRIVATE_NETWORK=true",
    "SSCRM_ENVIRONMENT=${var.environment}",
    "JDK_JAVA_OPTIONS=${join(" ", concat(local.jmx_options, local.jfr_options))}",
  ]

  # The app.  Published on 127.0.0.1 only: this computer can reach it, other computers can't.
  ports {
    internal = 8080
    external = var.host_port
    ip       = "127.0.0.1"
  }

  # Monitoring (JMX).  Same number inside and out, also 127.0.0.1 only.
  ports {
    internal = var.jmx_port
    external = var.jmx_port
    ip       = "127.0.0.1"
  }

  networks_advanced {
    name = docker_network.sscrm.name
  }

  volumes {
    volume_name    = docker_volume.logs.name
    container_path = "/app/data"
  }

  labels {
    label = "project"
    value = local.project_label
  }

  labels {
    label = "sscrm.version"
    value = var.image_tag
  }

  lifecycle {
    # Safety rail: never apply the prod settings to the staging state, or the reverse.
    precondition {
      condition     = terraform.workspace == var.environment
      error_message = "Workspace \"${terraform.workspace}\" does not match environment \"${var.environment}\". Run: terraform workspace select ${var.environment}"
    }
  }
}
