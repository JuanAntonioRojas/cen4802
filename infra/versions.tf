# =============================================================================
# versions.tf - which Terraform and which provider this configuration needs
#
# A "provider" is the plugin that lets Terraform manage one kind of platform.
# kreuzwerker/docker talks to Docker Desktop, so no cloud account is needed.
# `terraform init` downloads it and records the exact version in
# .terraform.lock.hcl (committed, so every run uses the same version).
# =============================================================================

terraform {
  required_version = ">= 1.6.0"

  required_providers {
    docker = {
      source  = "kreuzwerker/docker"
      version = "~> 4.0"
    }
  }

  # Final Project: the state lives OUTSIDE the project folder, in one fixed place,
  # so Jenkins and a person at the keyboard both see the same staging and prod.
  # scripts/deploy.ps1 fills in the folder when it runs `terraform init`.
  # Each Terraform workspace ("staging", "prod") gets its own state file there.
  backend "local" {}
}

provider "docker" {
  # Docker Desktop on Windows listens on a named pipe, not the Linux socket.
  host = var.docker_host
}
