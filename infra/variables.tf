# =============================================================================
# variables.tf - the settings that change between environments or releases
#
# Per-environment values live in envs/staging.tfvars and envs/prod.tfvars.
# The image tag is NOT in those files: the pipeline passes it on every deploy
# (-var image_tag=...), because it changes with every release.
# Each variable has a validation rule, so a bad value is rejected BEFORE
# anything is created.
# =============================================================================

variable "docker_host" {
  description = "How Terraform reaches Docker. Docker Desktop on Windows uses a named pipe. (Some newer installs use npipe:////./pipe/dockerDesktopLinuxEngine; `docker context ls` shows which.)"
  type        = string
  default     = "npipe:////.//pipe//docker_engine"
}

variable "environment" {
  description = "Which copy of SSCRM this is. Must match the Terraform workspace."
  type        = string

  validation {
    condition     = contains(["staging", "prod"], var.environment)
    error_message = "environment must be \"staging\" or \"prod\"."
  }
}

variable "image_tag" {
  description = "Which build to run, for example b14-a1b2c3d. The image sscrm:<tag> must already exist (the pipeline builds it)."
  type        = string

  validation {
    condition     = can(regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,63}$", var.image_tag))
    error_message = "image_tag must be a valid Docker tag (letters, digits, dot, dash, underscore)."
  }
}

variable "host_port" {
  description = "Port on this computer where SSCRM is published (http://localhost:<port>/)."
  type        = number

  validation {
    condition     = var.host_port >= 1024 && var.host_port <= 65535
    error_message = "host_port must be between 1024 and 65535."
  }
}

variable "jmx_port" {
  description = "JMX port for monitoring (TaskMonitor, JConsole, JDK Mission Control). Published on 127.0.0.1 only."
  type        = number

  validation {
    condition     = var.jmx_port >= 1024 && var.jmx_port <= 65535
    error_message = "jmx_port must be between 1024 and 65535."
  }
}

variable "log_level" {
  description = "SSCRM log level, passed to the container as SSCRM_LOG_LEVEL."
  type        = string
  default     = "INFO"

  validation {
    condition     = contains(["SEVERE", "WARNING", "INFO", "FINE"], var.log_level)
    error_message = "log_level must be SEVERE, WARNING, INFO, or FINE."
  }
}

variable "memory_mb" {
  description = "Memory limit for the SSCRM container, in MB. The JVM sizes its heap from this."
  type        = number
  default     = 512

  validation {
    condition     = var.memory_mb >= 256 && var.memory_mb <= 4096
    error_message = "memory_mb must be between 256 and 4096."
  }
}

variable "enable_profiling" {
  description = "Run a continuous Java Flight Recorder (JFR) recording. Used in staging, off in production."
  type        = bool
  default     = false
}
