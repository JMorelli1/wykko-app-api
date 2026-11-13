# Competitor registration API — email optional

Registration and update now require **first name and last name only**. The administrator login still requires an email.
Request payload: `{ "firstName": "Taylor", "lastName": "Chen" }`.
Optional `email` is still accepted from existing clients, and its format is checked if supplied.
A PATCH that omits email preserves an existing email. POST without email stores SQL NULL.
`email` remains in JSON responses and is null for records with no email.

## Database

The entity now accepts a null email. `postgres/04-competitor-registrations.sql`
uses a nullable email column on newly initialized databases.
`postgres/05-competitor-email-optional.sql` alters *existing* databases safely.

Testcontainers is configured to run both scripts at startup.
`bootTestRun` creates a temporary database: restart the backend after updating the files.
For a persistent `docker compose` PostgreSQL database, run **both** scripts in order from the API directory.
PostgreSQL does not re-run the `docker-entrypoint-initdb.d` scripts on an existing database volume, so an old database may not have the `competitor_registrations` table yet.

```powershell
docker compose exec -T db psql -v ON_ERROR_STOP=1 -U dbuser -d wykko-app-db -f /docker-entrypoint-initdb.d/04-competitor-registrations.sql
docker compose exec -T db psql -v ON_ERROR_STOP=1 -U dbuser -d wykko-app-db -f /docker-entrypoint-initdb.d/05-competitor-email-optional.sql
```

Use the actual database username and database name if you changed the Compose defaults.
The first script creates the competitor table if it does not exist; the second permits null email values for an already existing table.

This preserves existing tournaments and registrations. It does not touch administrator login email.

Run `./gradlew.bat test` and restart `./gradlew.bat bootTestRun --args="--spring.profiles.active=demo"`.

**Warning:** scored-event deletion blocking remains an integration dependency on the event/scoring backend.
