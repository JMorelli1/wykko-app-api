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

The routes below start with `/tournaments/{tournamentId}/events/{eventId}/scores`.
Administrators can score any event, including events without a scorekeeper.
Scorekeepers can score their assigned events. All requests require a session
cookie. Writes also require a CSRF token. Calculate, post, and unpost take an
empty body.

| Request | What it does |
| --- | --- |
| `GET` | Lists the event's saved scores. |
| `PUT` | Enters or corrects a score using `entryId`, `judgeChairNumber`, and `score`. The event needs an assigned ring. |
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

To fill in missing scores for local testing, run `./script/seed-event-scores.sh 42`
for one event or `./script/seed-event-scores.sh all` for every eligible event
across open tournaments while the Compose database is running. Events need at
least one entry. If an event has no ring, the script assigns the available ring
with the lowest ID in the same tournament. Rings used only by finished events
are available for reuse. Bulk mode reports skipped events, including events
without an available ring, events with posted results, and events in closed
tournaments. The script preserves existing scores and marks a draft stale when
it adds scores.
To test the export, calculate and post each event's standings, then close the
tournament.

## Tournament status

Tournament responses include `status`. New tournaments start in `SETUP`.
Administrators and scorekeepers can identify the current tournament by finding
the `ACTIVE` item in `GET /tournaments`. If none is active, the list has no
`ACTIVE` item.

Administrators can send `POST /tournaments/{tournamentId}/activate` with an empty
body, a session cookie, and a CSRF token. It returns `200 OK` with the saved
`ACTIVE` tournament, including on retries. Any `SETUP` tournament can be
activated. If another tournament is active, the API returns
`409 ACTIVE_TOURNAMENT_EXISTS`. A closed tournament returns
`409 TOURNAMENT_CLOSED`.

Administrators can send `POST /tournaments/{tournamentId}/close` with the same
session, CSRF, and empty-body requirements. Both `SETUP` and `ACTIVE` tournaments
can close. Post every event's results first or the API returns
`409 TOURNAMENT_EVENTS_NOT_POSTED`. An empty tournament can close. The API
returns `200 OK` with the saved `CLOSED` tournament, including on retries.
Closing the active tournament frees the slot for another tournament.

Setup and scoring writes are available in both open statuses. After permanent
closure they return `409 TOURNAMENT_CLOSED`. Tournament data and published
results remain readable under their existing permissions.

Use `@TournamentRequired` on public service methods that target an existing
tournament. Set `readOnly = true` for reads. Writes use the default and lock
the tournament through the transaction. When the tournament ID is the second
argument, set `tournamentIdArgument = 1`. Call annotated methods through their
injected service bean so the proxy runs.

## Download tournament results

An administrator with a valid session can send
`GET /tournaments/{tournamentId}/results/export` to download
`<tournament_name>-<YYYY-MM-DD>-results.xlsx`. The date comes from the
tournament start time in UTC. Close the tournament before
downloading it. An open tournament returns `409 TOURNAMENT_NOT_CLOSED`.

| Tab | Contents |
| --- | --- |
| Overview | Tournament name, venue, start time in UTC, status, and counts of registered competitors, events, and posted results. |
| Competitors | Registration ID and final roster name for every registered competitor. |
| Events | Event ID, event name, ring, judge count, registration ID, posted competitor name, place, placement points, and average. Unplaced entries have a blank place. |

## Test and build

Run `./gradlew test` and open `build/reports/tests/test/index.html` for the test
report. Run `./gradlew build` to test and package the API in `build/libs/`.
