# SSCRM: Final Project, an Integrated DevOps Workflow

**CEN 4802C, Prof. O'Toole**

**Application:** Super Simple CRM (SSCRM), Java 21 and Maven, the same app used all semester

**Advanced enhancement:** staging → production delivery pipeline with a security gate and rollback

<br>

\---

## The workflow in one picture

```mermaid
flowchart LR
    dev\[Feature branch] -->|pull request| gha\[GitHub Actions<br/>tests + image scan]
    gha -->|green check, merge| main\[main]
    main --> j1\[Jenkins: build + unit tests + package]
    j1 --> j2\[Container image<br/>sscrm:b14-a1b2c3d]
    j2 --> j3\[Security scan<br/>Trivy gate]
    j3 --> stg\[Terraform: STAGING :8081<br/>FINE logs, JFR profiling]
    stg --> s1\[Smoke test /health]
    s1 --> ok{Approve?}
    ok -->|Promote| prod\[Terraform: PRODUCTION :8080<br/>same image, INFO logs]
    prod --> s2\[Smoke test]
    s2 -->|fails| rb\[Automatic rollback<br/>to last healthy build]
    prod -.-> mon\[TaskMonitor / JConsole via JMX<br/>/health, /logs]
```

**Build once, deploy many.** Each commit becomes one tagged image. That same image is tested in staging and then promoted to production. Rolling back means deploying an older tag, which takes seconds because nothing is rebuilt.

<br>

\---

## Where each required concept lives

|Concept|Where|What it does in the workflow|
|-|-|-|
|**Version control**|GitHub, feature branches and pull requests|Every change goes through a PR, and CI must be green before merging|
|**Build automation**|`pom.xml` (Maven), `Dockerfile`|One command compiles, tests, and packages the app, locally, in CI, and inside the image build|
|**Unit testing**|`src/test/java/` (14 JUnit 5 tests)|Run in GitHub Actions, in Jenkins (with the JUnit report), and again inside the image build|
|**Continuous integration**|`.github/workflows/ci.yml`, `Jenkinsfile`|Cloud CI on every push and PR, plus the Jenkins pipeline on the workstation|
|**Containerization**|`Dockerfile`, `.dockerignore`|Two-stage image, non-root user, version baked in (`SSCRM\_VERSION`)|
|**Deployment**|`scripts/deploy.ps1`, Jenkins stages|The same Terraform deploy for staging and prod, with a manual approval gate|
|**Logging**|`logging.properties`, `/logs` page, Docker volume|Per-environment log level (FINE in staging, INFO in prod), and the log survives container replacement|
|**Monitoring**|`/health` (`HealthPage.java`), JMX ports, `scripts/status.ps1`|Health self-check for machines, JMX for TaskMonitor/JConsole/JMC, and one status screen for both environments|
|**Profiling**|`profiling/` (Assignment 9), `scripts/profile-staging.ps1`|JFR runs continuously in staging. The workload plus recording plus analysis run in one command|
|**Infrastructure as Code**|`infra/` (Terraform + kreuzwerker/docker)|Two environments from one config, using workspaces and per-env `.tfvars` files|
|**Enhancement**|`security-scan.ps1`, `smoke-test.ps1`, `rollback.ps1`, `Jenkinsfile`|Security gate, staging → prod promotion, automatic and manual rollback|

<br>

\---

## The two environments

||Staging|Production|
|-|-|-|
|App|[http://localhost:8081/](http://localhost:8081/)|[http://localhost:8080/](http://localhost:8080/)|
|Health|[http://localhost:8081/health](http://localhost:8081/health)|[http://localhost:8080/health](http://localhost:8080/health)|
|JMX (monitoring)|`127.0.0.1:9011`|`127.0.0.1:9010`|
|Log level|FINE|INFO|
|Memory|384 MB|512 MB|
|Profiling (JFR)|on|off|
|Terraform workspace|`staging`|`prod`|
|Settings file|`infra/envs/staging.tfvars`|`infra/envs/prod.tfvars`|

Both are published on `127.0.0.1` only. The dashboard shows a colored badge (**STAGING** or **PROD**) with the build number, so the two can't be confused on screen. Sign in with **demo / Abracadabra** (local classroom login).

<br>

\---

## One-time setup (Windows)

1. **Docker Desktop** running with Linux containers.
2. **Terraform 1.6+** (`winget install Hashicorp.Terraform`), **JDK 21**, **Maven**, **Git**.
3. **Jenkins** (already set up for the midterm) with a *Pipeline from SCM* job pointing at this repo. The Jenkins service needs `terraform`, `mvn`, `git`, and `docker` on its PATH. Restart Jenkins after installing Terraform.
4. The state folder `C:\\sscrm-state` is created on first use. To use another folder, set `SSCRM\_STATE\_DIR` for both Jenkins and your PowerShell.
5. Check the Terraform files once:

```powershell
cd infra
terraform init -backend=false
terraform fmt -check
terraform validate
```

If PowerShell blocks the scripts, run this once in the window: `Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass`

<br>

\---

## Running it

### Through Jenkins (the normal way)

**Build with Parameters → ACTION = `release`**

Checkout → Build \& Unit Tests → Package → Container Image → Security Scan → Deploy Staging → Verify Staging → **Approval** → Deploy + Verify Production → status.

* **ACTION = `rollback-prod`** puts the previous healthy build back in production. Fill in `ROLLBACK\_TAG` to choose a specific build.
* If production fails its smoke test, the pipeline **rolls back automatically**.

### By hand (same scripts Jenkins uses)

```powershell
.\\scripts\\build-image.ps1   -Tag b1-manual
.\\scripts\\security-scan.ps1 -Tag b1-manual
.\\scripts\\deploy.ps1        -Env staging -Tag b1-manual
.\\scripts\\smoke-test.ps1    -Env staging -ExpectVersion b1-manual
.\\scripts\\deploy.ps1        -Env prod    -Tag b1-manual -PlanOnly   # preview only
.\\scripts\\deploy.ps1        -Env prod    -Tag b1-manual
.\\scripts\\smoke-test.ps1    -Env prod    -ExpectVersion b1-manual
.\\scripts\\status.ps1
.\\scripts\\rollback.ps1      -Env prod
.\\scripts\\profile-staging.ps1 -Rounds 40
```

### Monitoring

* **TaskMonitor / JConsole / JDK Mission Control:** connect to `127.0.0.1:9010` (prod) or `127.0.0.1:9011` (staging), or use the full URL `service:jmx:rmi:///jndi/rmi://127.0.0.1:9010/jmxrmi`.
* **`/health`** returns JSON with status, version, environment, uptime, lead count, and heap use. It returns **503 DOWN** if the dashboard calculations fail, so the pipeline treats a broken release as unhealthy even when the server answers.
* **`.\\scripts\\status.ps1`** asks Docker what's running and each app how it's doing, then shows the release history.

### Cleanup

```powershell
.\\scripts\\destroy.ps1 -Env staging
.\\scripts\\destroy.ps1 -Env prod
```

Terraform lists what it will remove and asks for `yes`. The log volume goes too. The `sscrm:\*` images are kept on purpose, because they're what rollback uses. Remove old ones with `docker image rm sscrm:<tag>`.

<br>

\---

## Design decisions

* **Terraform deploys images, it doesn't build them** (a change from Assignment 10). The image is built, tested, and scanned once, and then the identical image moves through the environments. Rebuilding for production would mean production runs something staging never tested.
* **Workspaces + a precondition.** One config, two states. The container refuses to deploy if the workspace and the `environment` setting disagree, so prod settings can't land in staging's state.
* **The state lives outside the repo** (`C:\\sscrm-state`), so Jenkins and a person at the keyboard manage the same environments, and no state file is ever committed.
* **Rollback picks the last build that passed its smoke test,** from a release history the scripts keep. It never picks just the last thing deployed.
* **Trivy is pinned to 0.69.3 and runs as a container.** In March 2026, Trivy releases 0.69.4–0.69.6 were poisoned and most `trivy-action` tags were rewritten to steal CI secrets. The scanner is part of the supply chain, so it is pinned like any other dependency. The gate fails on *fixable* CRITICAL findings only.
* **`memory\_swap` is set explicitly,** which fixes the plan drift found in Assignment 10.

<br>

\---

## Files

|Location|Purpose|
|-|-|
|`src/main/java/`|11 classes; `HealthPage` is new (the `/health` report)|
|`src/test/java/`|14 JUnit 5 tests (`HealthPageTest` is new)|
|`Dockerfile`, `.dockerignore`|Two-stage image with the version baked in|
|`infra/\*.tf`, `infra/envs/\*.tfvars`|Terraform for staging and production|
|`scripts/`|build, scan, deploy, smoke test, rollback, status, profile, destroy|
|`Jenkinsfile`|Delivery pipeline on the workstation|
|`.github/workflows/ci.yml`|CI in GitHub's cloud|
|`profiling/`|Assignment 9 profiling scripts (unchanged, reused by `profile-staging.ps1`)|

<br>

\---

## Acknowledgement

This project builds on my earlier SSCRM assignments (CI, containerization, logging, monitoring, profiling, IaC). I used AI assistance with portions of the code and configuration. I reviewed it, ran it, and am responsible for the demonstration and the conclusions in it.















Save that short SHA in your notes:

3b3ec59

