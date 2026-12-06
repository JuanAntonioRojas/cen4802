#  ============================================================================
#  Dockerfile  -  how to package SSCRM as a container image
#
#  The pipeline builds this image (Jenkins, or scripts/build-image.ps1 by hand);
#  Terraform then deploys it by its tag (see infra/main.tf).
#  It has two stages:
#      1) "build"   uses a Maven image to compile SSCRM and run the unit tests.
#      2) "runtime" copies ONLY the compiled classes into a small Java runtime image.
#  The final image doesn't contain Maven, the source code, or the tests.
#
#  Final Project: the pipeline passes the build name, for example
#      docker build --build-arg SSCRM_VERSION=b14-a1b2c3d -t sscrm:b14-a1b2c3d .
#  The version is baked INTO the image, so the exact same image (and the same
#  version label) moves from staging to production.  "Build once, deploy many."
#  ============================================================================

# ---- Stage 1: compile and test --------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src

# Copy pom.xml first, so Docker can reuse the downloaded libraries when only the code changes.
COPY pom.xml .
RUN mvn -q -B dependency:go-offline

COPY src ./src
# "package" also runs the JUnit tests; a failing test stops the image build.
RUN mvn -q -B package


# ---- Stage 2: run ----------------------------------------------------------
FROM eclipse-temurin:21-jre

# Run as a normal user instead of root.
RUN useradd --system --uid 10001 sscrm \
 && mkdir -p /app/data \
 && chown sscrm /app/data

COPY --from=build /src/target/classes /app/classes

# The build name ("dev" when built by hand).  /health and the dashboard badge show it.
ARG SSCRM_VERSION=dev
ENV SSCRM_VERSION=${SSCRM_VERSION}
LABEL org.opencontainers.image.title="SSCRM" \
      org.opencontainers.image.version="${SSCRM_VERSION}" \
      org.opencontainers.image.source="https://github.com/JuanAntonioRojas/cen4802"

# /app/data is the working folder, so sscrm.log is written here.
# Terraform mounts a Docker volume on it, so the log survives when the container is replaced.
WORKDIR /app/data
USER sscrm

EXPOSE 8080
ENTRYPOINT ["java", "-cp", "/app/classes", "Main"]
