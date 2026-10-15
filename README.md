# WYKKO API

The Java backend for WYKKO RingReady.

## Before you start

1. Install Java Development Kit (JDK) 21.
2. Start Docker Desktop or Rancher Desktop. For Rancher Desktop, select the **Moby (dockerd)** container engine.
3. Open a terminal in the `wykko-app-api` folder, which contains `gradlew`.

Check that Java and Docker are available:

```sh
java -version
docker ps
```

Java should report version 21. Docker should show a container list; an empty list
is fine. You do not need to install Gradle or PostgreSQL separately.

On Windows PowerShell, replace `./gradlew` with `.\gradlew.bat` in the commands below.

### Rancher Desktop on macOS

Before running the Gradle commands, paste these settings into the same terminal:

```sh
export DOCKER_HOST="unix://$HOME/.rd/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
export TESTCONTAINERS_HOST_OVERRIDE="$(rdctl info --field ip-address)"
```

These settings let the tests connect to Rancher Desktop. Repeat this step when
you open a new terminal or restart Rancher Desktop. The `rdctl info` command
requires [Rancher Desktop 1.21.0 or newer](https://github.com/rancher-sandbox/rancher-desktop/releases/tag/v1.21.0).
Docker Desktop users can skip this step.

## Run the API

```sh
./gradlew bootTestRun
```

This starts the API at `http://localhost:8080` and creates a temporary PostgreSQL
database automatically. The first run may take a few minutes to download files.
Wait for the terminal message confirming that the application has started.

Press **Ctrl+C** to stop. The temporary database and its data are discarded when
the application stops. Use `bootTestRun` for this setup so the database is created
for you.

### Run with Docker Compose instead

Use this option to keep database data between runs:

```sh
docker compose up --build api
```

This starts the API and database in Docker. The API uses `http://localhost:8000`
with this option. Press **Ctrl+C** to stop; database data stays in a Docker volume.

## Test and build

Run the tests:

```sh
./gradlew test
```

Wait for `BUILD SUCCESSFUL`. Tests cover the User controller, service, and
repository, plus application startup. Database tests create their own temporary
PostgreSQL database.
Open `build/reports/tests/test/index.html` in a browser to see the results.

To run the tests and package the application together:

```sh
./gradlew build
```

The packaged application is saved in `build/libs/`. GitHub Actions also builds
and tests pull requests and pushes to `main` automatically.

## If something goes wrong

- **Docker connection error:** Check that Docker Desktop or Rancher Desktop has finished starting. Run `docker ps` again.
- **Rancher Desktop connection timeout:** Run the macOS settings above again, then retry your command.
- **`rdctl info` is not recognized:** Check `rdctl version` and update Rancher Desktop to 1.21.0 or newer.
- **Tests work in the terminal but fail in IntelliJ:** Run them from the same terminal for now. IntelliJ run configurations need their own environment variables.

For other container setups, see the [Testcontainers setup guide](https://java.testcontainers.org/supported_docker_environment/).
