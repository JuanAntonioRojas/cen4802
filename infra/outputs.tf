# =============================================================================
# outputs.tf - values Terraform prints after `apply` (and on `terraform output`)
# =============================================================================

output "environment" {
  value = var.environment
}

output "version" {
  description = "The build running in this environment."
  value       = var.image_tag
}

output "sscrm_url" {
  description = "Where to open SSCRM in the browser."
  value       = "http://localhost:${var.host_port}/"
}

output "health_url" {
  description = "The health report the smoke test reads."
  value       = "http://localhost:${var.host_port}/health"
}

output "jmx_url" {
  description = "Connect TaskMonitor, JConsole, or JDK Mission Control here."
  value       = "service:jmx:rmi:///jndi/rmi://127.0.0.1:${var.jmx_port}/jmxrmi"
}

output "container_name" {
  value = docker_container.sscrm.name
}

output "volume_name" {
  value = docker_volume.logs.name
}

output "settings" {
  description = "The settings this container is running with."
  value = {
    host_port        = var.host_port
    jmx_port         = var.jmx_port
    log_level        = var.log_level
    memory_mb        = var.memory_mb
    enable_profiling = var.enable_profiling
  }
}
