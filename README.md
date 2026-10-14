# WYKKO API

WYKKO RingReady REST application using Java 21 and the included Gradle wrapper.
Install JDK 21 and start a Docker-compatible runtime before running the commands
below. On Windows, use `gradlew.bat` instead of `./gradlew`.

For Rancher Desktop on macOS with the VZ backend and administrative access
disabled, set these variables in your terminal first:

```sh
export DOCKER_HOST="unix://$HOME/.rd/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
export TESTCONTAINERS_HOST_OVERRIDE=$(rdctl shell ip -4 addr show vznat | awk '/inet / {sub("/.*", "", $2); print $2}')
```

These are local runtime settings; GitHub Actions does not need them. See the
[Testcontainers runtime guide](https://java.testcontainers.org/supported_docker_environment/#rancher-desktop)
for other configurations.

## Build and test

```sh
./gradlew test
./gradlew build
```

`test` runs the Spring application-context smoke test. `build` also runs the tests
and packages the application in `build/libs/`. The test report is available at
`build/reports/tests/test/index.html`.

Tests start a disposable PostgreSQL 17 database using Testcontainers
(`postgres:17-alpine`). Spring Boot supplies the connection details automatically;
no database installation, fixed port, or credentials need to be configured.
The first run downloads the container image. The database is removed after the
test context shuts down.

The smoke test checks that the Spring context, including JPA and security, starts
and executes a query against PostgreSQL. API and business-rule tests will be added
as those features are implemented.

## Run locally with PostgreSQL

```sh
./gradlew bootTestRun
```

This starts the API on port 8080 with the same disposable PostgreSQL setup. Stop
it with Ctrl+C; database contents are discarded. Docker Compose is disabled for
this launcher because Testcontainers manages the database. Regular `bootRun`
still requires separate database configuration.

## Continuous integration

GitHub Actions runs `./gradlew build --no-daemon` on Java 21 for pull requests,
pushes to `main`, and manual runs. Gradle dependencies are cached between runs.
Testcontainers uses Docker on the Ubuntu runner to start PostgreSQL; no separate
GitHub Actions database service or secrets are required.
