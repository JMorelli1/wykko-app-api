# WYKKO API

The Java backend for WYKKO RingReady.

## Run locally

Install JDK 21 and start Docker Desktop or Rancher Desktop with the **Moby (dockerd)**
engine. From the repository root, run:

```sh
./gradlew bootTestRun --args='--spring.profiles.active=demo'
```

The API runs at `http://localhost:8080`. Gradle starts a temporary PostgreSQL
database and discards its data when you stop the API with **Ctrl+C**. In Windows
PowerShell, use `.\gradlew.bat` in place of `./gradlew`.

### Rancher Desktop on macOS

With Rancher Desktop 1.21.0 or newer, run these commands in the same terminal before running the API or tests:

```sh
export DOCKER_HOST="unix://$HOME/.rd/docker.sock"
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock
export TESTCONTAINERS_HOST_OVERRIDE="$(rdctl info --field ip-address)"
```

If Gradle cannot connect to Docker, check that `docker ps` works in that terminal.

### Run with Docker Compose instead

```sh
docker compose up --build api
```

The API runs at `http://localhost:8000` with the `demo` profile enabled by default.
Override the profile with `SPRING_PROFILES_ACTIVE`.

PostgreSQL runs the scripts in `postgres/` when it creates a fresh database. If
you are rebuilding after a schema change, run `docker compose down --volumes`
before starting Compose again. **This deletes the local database and its data.**

## Sign in with Postman

The demo password is `demo` for both `admin@wykko.example` and `scorekeeper@wykko.example`.

1. Send `GET /auth/csrf` and copy the `token` value from the response.
2. Send `POST /auth/login` with the token in the `X-CSRF-TOKEN` header. Set the
   body to **x-www-form-urlencoded** and enter the `email` and `password` fields.
3. Send `GET /auth/me`. A `200 OK` confirms that Postman is sending the session cookie.
4. Get a fresh token from `GET /auth/csrf` after login. Use it in the
   `X-CSRF-TOKEN` header for requests that change data, including `POST /auth/logout`.

Use the same hostname throughout so Postman can reuse the cookies. Sessions
expire eight hours after login by default. If you receive `401 Unauthorized`,
sign in again. If you receive `403 INVALID_CSRF`, fetch a fresh token with the
same cookies.

## Manage user accounts

Admins can create accounts with `POST /users` and list them with `GET /users`.
Use `GET /users?role=scorekeeper` to list real scorekeepers. Create requests accept
`firstName`, `lastName`, `email`, `accountRole` (`ADMIN` or `SCOREKEEPER`), and
`initialPassword`.

For a real scorekeeper, use `GET /users/{id}` to view the account, `PATCH /users/{id}`
to update the name or email, or `POST /users/{id}/password` with a `password` field
to reset the password and end existing sessions. `DELETE /users/{id}` removes the
account and clears its event assignments.

## Score events and publish standings

Use `/tournaments/{tournamentId}/events/{eventId}/scores` as the base path.
Admins can score any event. Scorekeepers can score their assigned events.
Use a session cookie for all requests and a CSRF token for writes. The three
POST requests take an empty body.

| Request | What it does |
| --- | --- |
| `GET` | Lists saved scores. |
| `PUT` | Saves a score for an event with a ring. Send `entryId`, `judgeChairNumber`, and `score`. |
| `POST /calculate` | Requires a score for every entry from every judge. Saves and returns draft standings. |
| `POST /post` | Publishes the current draft and marks the event `FINISHED`. A missing or stale draft returns `409 CALCULATION_REQUIRED`. |
| `POST /unpost` | Returns published standings to `DRAFT` and keeps the event `FINISHED`. |
| `GET /published` | Returns official standings to admins and the assigned scorekeeper. Returns `404 RESULTS_NOT_PUBLISHED` while results are unpublished. |

Standings include each entry's placement total, average, and place. Competitors
can share a place, including fourth. Entries below fourth have a `null` place.

Unpost before correcting published scores. Changes to scores, entries, or judge
count make an existing draft `STALE`. Recalculate and review it before posting
again. An unchanged draft can be reposted immediately. The roster, judge count,
and ring assignment stay locked after an event finishes.

With the Compose database running, use `./script/seed-event-scores.sh 42` to
fill in missing scores for event 42 or pass `all` to seed eligible events across
open tournaments. The script assigns a free ring in the same tournament when
needed, reuses rings from finished events, and reports skipped events in bulk
mode. Added scores make an existing draft stale.

## Tournament status

New tournaments start in `SETUP`. Use `GET /tournaments` to find the current
`ACTIVE` tournament.

Admins use these routes with a session cookie, a CSRF token, and an empty body.
Both return the saved tournament on success, including on retries.

| Request | What it does |
| --- | --- |
| `POST /tournaments/{tournamentId}/activate` | Activates a tournament in `SETUP`. If another tournament is active, returns `409 ACTIVE_TOURNAMENT_EXISTS`. |
| `POST /tournaments/{tournamentId}/close` | Closes a tournament in `SETUP` or `ACTIVE`. If any event has unposted results, returns `409 TOURNAMENT_EVENTS_NOT_POSTED`. Tournaments with no events can close. |

Closure is permanent. Reads remain available under existing permissions.
Tournament writes return `409 TOURNAMENT_CLOSED`.

For service methods that target an existing tournament, use
`@TournamentRequired` through an injected service bean. Set `readOnly = true`
for reads and `tournamentIdArgument = 1` when the ID is the second argument.
Writes lock the tournament for the transaction.

## Download tournament results

Admins can download results with `GET /tournaments/{tournamentId}/results/export`.
Close the tournament first to avoid `409 TOURNAMENT_NOT_CLOSED`.

The file is named `<tournament_name>-<YYYY-MM-DD>-results.xlsx` using the UTC
start date. It includes **Overview** for tournament details and counts,
**Competitors** for the full roster, and **Events** for posted standings.

## Test and build

Run `./gradlew test` and open `build/reports/tests/test/index.html` for the test
report. Run `./gradlew build` to test and package the API in `build/libs/`.
