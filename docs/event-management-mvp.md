# Event backend MVP checkpoint

Branch: `codex/event-management-mvp`, based on CK46 commit d63a882.
Original checkout remains on main. This working copy is independent.

## UI contract for review
All routes require an administrator session (existing tournaments:manage permission).
POST, PATCH, and DELETE also require the existing X-CSRF-TOKEN header.

- POST /tournaments/{tournamentId}/events: JSON {"name":"Open forms","judgeCount":3}; returns 201 and Location.
- GET /tournaments/{tournamentId}/events: returns an array, empty for an existing tournament with no events.
- GET /tournaments/{tournamentId}/events/{eventId}: returns the selected event.
- PATCH /tournaments/{tournamentId}/events/{eventId}: JSON {"name":"New name"}, {"judgeCount":5}, or both fields; returns the updated event. Omitted or null fields preserve existing values; {} is a no-op.

Response: {"eventId":1,"tournamentId":1,"name":"Open forms","judgeCount":3,"status":"SETUP","scorekeeperId":null,"createdAt":"2026-11-05T01:00:00Z"}.
The timestamp shown is illustrative. Identifiers and time are server generated.
Only name and judgeCount are mapped from requests; other fields cannot change status or assignments. Judge counts must be positive odd integers; one is allowed and no business maximum is imposed. POST requires both fields. PATCH validates all supplied fields before changing either value.
Names are stripped of surrounding whitespace; blank, over 255 characters, or NUL-containing names return 400 INVALID_INPUT. Missing names are invalid for POST and preserve the existing name for PATCH.
Unknown tournament: 404 TOURNAMENT_NOT_FOUND. Missing or foreign event: 404 EVENT_NOT_FOUND.
Save failure: 500 EVENT_SAVE_FAILED. Existing login/CSRF error formats are preserved.
Reads currently follow CK46 administrator-only policy too.

## Database setup
Fresh databases use postgres/01-schema.sql. Existing CK46 databases need docs/event-management-existing-database.sql applied once before running this version. Databases that already have events but lack judge_count also need docs/event-judge-count-existing-database.sql applied once. Fresh databases already include this column. The application validates schema; it does not migrate it automatically. No existing database was changed during implementation.

## Event deletion and ring assignment

- DELETE /tournaments/{tournamentId}/events/{eventId} returns 200 for an event with an empty roster. A populated roster returns 409 EVENT_DELETE_BLOCKED. PostgreSQL enforces the roster dependency even when entries are written concurrently.
- PATCH /tournaments/{tournamentId}/events/assignToRing accepts eventId and ringId and returns the updated event, including ringId and its roster. A ring already in use returns 409 RING_ALREADY_ASSIGNED. Ring IDs are scoped to the selected tournament.
- Existing databases with the events and rings tables must apply [event-ring-assignment-existing-database.sql](event-ring-assignment-existing-database.sql) before starting this version. Fresh databases already include the assignment schema.

Posting and scorekeeper assignment are separate work.

## Run and review
Use Java 21 and start Docker Desktop, then run ./gradlew test from the repository folder. Integration tests use disposable PostgreSQL containers and the production initialization SQL.
Review this contract with the UI developer before connecting the frontend. No message has been sent and nothing has been pushed.
