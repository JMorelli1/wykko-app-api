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

## Sign in with a persistent session

After you sign in, the API stores your session in PostgreSQL and sends back a
cookie that identifies it. You stay signed in for eight hours from login, or
until you log out.

Use the Postman desktop app to try this without shell commands or `jq`.
[Postman saves and sends session cookies automatically](https://learning.postman.com/latest-v-12/docs/use/send-requests/response-data/cookies).
Treat the session cookie like a password.

Start the API with the `demo` profile enabled, as shown under [Demo accounts](#demo-accounts).
The examples below use `http://localhost:8000` for Docker Compose. If you start
the API with `./gradlew bootTestRun`, use port `8080` in every request instead.
Keep using the same hostname throughout so Postman can send the saved cookie.

### 1. Get a CSRF token

A cross-site request forgery (CSRF) token is an extra value the API requires when
you sign in or change data. Send this request in Postman by choosing **GET**,
entering the URL, and clicking **Send**:

```http
GET http://localhost:8000/auth/csrf
```

The response looks like this; your token will be different:

```json
{
  "token": "your-csrf-token",
  "headerName": "X-CSRF-TOKEN"
}
```

Copy the `token` value without the surrounding quotes. Postman also saves a
cookie from this response, which must accompany the login request.

### 2. Sign in

Create a new request with method **POST** and this URL:

```http
POST http://localhost:8000/auth/login
```

In **Headers**, add `X-CSRF-TOKEN` as the key and paste your copied token as the value.

In **Body**, select **x-www-form-urlencoded** and add these two fields:

```text
email       admin@wykko.example
password    demo
```

Postman sets the form's content type automatically. Click **Send**. A successful
login returns `200 OK` with your account details and session expiry (`expiresAt`,
in UTC):

```json
{
  "id": 6,
  "firstName": "Demo",
  "lastName": "Admin",
  "email": "admin@wykko.example",
  "accountRole": "admin",
  "permissions": ["competitors:manage", "tournaments:manage", "tournaments:read", "users:create", "users:read"],
  "expiresAt": "2026-10-25T20:00:00Z"
}
```

### 3. Check that you are signed in

Create and send this **GET** request:

```http
GET http://localhost:8000/auth/me
```

Postman sends the saved session cookie automatically. You do not need to send
your email, password, or CSRF token for this request. A `200 OK` response with
your account details confirms that the session works.

After login, get a fresh token from `/auth/csrf` before sending another **POST**
request, because signing in replaces the CSRF token. To sign out, send
`POST http://localhost:8000/auth/logout` with that fresh `X-CSRF-TOKEN` header.
A successful logout returns `204 No Content`.

If a request returns `401 Unauthorized`, sign in again. If it returns `403` with
`INVALID_CSRF`, get a fresh CSRF token and retry with the same saved cookies.

### Demo accounts
>The docker compose enables this by default, you can control this by setting a `SPRING_PROFILES_ACTIVE` env var in your terminal.

Enable the `demo` profile explicitly:

```sh
./gradlew bootTestRun --args='--spring.profiles.active=demo'
```

| Email | Public demo password | Account role |
| --- | --- | --- |
| `admin@wykko.example` | `demo` | `admin` |
| `scorekeeper@wykko.example` | `demo` | `scorekeeper` |

Provisioning preserves existing IDs, roles, and hashes on restart. Demo identities
are marked in the database and their emails are reserved against real-account
creation. With `demo` disabled, both demo logins and previously stored demo sessions
are rejected. Real accounts can authenticate with demo mode disabled. Existing
sample users without password hashes cannot log in.

### Permissions

| Role | Permissions |
| --- | --- |
| Admin | `users:read`, `users:create`, `users:manage`, `tournaments:read`, `tournaments:manage`, `competitors:manage` |
| Scorekeeper | `tournaments:read`, `scores:write`, `scores:calculate`, `scores:post`, `scores:unpost` |

`GET /auth/me` accepts either role. All unlisted application routes are denied.

### User account management

| Request | Permission | Result |
| --- | --- | --- |
| `GET /users` | `users:read` | List all users. Use `?role=scorekeeper` to list real scorekeepers. |
| `POST /users` | `users:create` | Create an account and return it with status `201`. |
| `GET /users/{id}` | `users:read` | Return a real scorekeeper account. |
| `PATCH /users/{id}` | `users:manage` | Update a real scorekeeper's profile and return the updated account. |
| `POST /users/{id}/password` | `users:manage` | Replace a real scorekeeper's password, invalidate their sessions, and return `204`. |
| `DELETE /users/{id}` | `users:manage` | Delete a real scorekeeper, clear their event assignments, and return `204`. Events and their entries are preserved. |

Creation accepts `firstName`, `lastName`, `email`, `accountRole` (`ADMIN` or
`SCOREKEEPER`), and `initialPassword`. Last name is required for every account.
Profile updates accept `firstName`, `lastName`, and `email`. Omitted fields
keep their values. Supplied profile fields must be nonblank strings. Password replacement
accepts a body with a `password` field. All writes require a CSRF token.

Account-by-ID operations return `404 USER_NOT_FOUND` for missing, admin, and
demo accounts. Duplicate emails return `409 EMAIL_EXISTS`. Signed-in
scorekeepers receive `403` on user management routes.

## Test and build

Run the tests:

```sh
./gradlew test
```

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

## Competitor registration API

See [COMPETITOR_FEATURE.md](COMPETITOR_FEATURE.md) for endpoints, required database migration, tests and deletion-scoring integration requirements.
