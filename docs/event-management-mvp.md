# Event backend MVP checkpoint

Branch: `codex/event-management-mvp`, based on CK46 commit d63a882.
Original checkout remains on main. This working copy is independent.

## UI contract for review
Event routes require a valid session. Administrators can manage all tournament events.
POST, PATCH and DELETE also require the existing X-CSRF-TOKEN header.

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
- PATCH /tournaments/{tournamentId}/events/assignScorekeeper accepts both `eventId` and `scorekeeperId` and returns the updated event. Only administrators may assign or replace a scorekeeper. Send an explicit null `scorekeeperId` to clear the assignment.
- Scorekeepers use the same tournament event list and detail URLs. Their list includes only their assignments. They can edit the name and judge count and list or add entries on their assigned events. Direct reads and edits of unassigned events or events assigned to someone else return `403 FORBIDDEN`.

## Database setup
Fresh databases use postgres/01-schema.sql. Existing CK46 databases need docs/event-management-existing-database.sql applied once before running this version. Databases that already have events but lack judge_count also need docs/event-judge-count-existing-database.sql applied once. Fresh databases already include this column. The application validates schema; it does not migrate it automatically. No existing database was changed during implementation.

## Deletion
DELETE /tournaments/{tournamentId}/events/{eventId} returns 204. A missing tournament or an event outside the selected tournament returns 404.
A restrictive foreign key referencing the event makes deletion fail with 409 EVENT_DELETE_BLOCKED. Entry and score schemas must use non-deferrable foreign keys with NO ACTION or RESTRICT, so concurrent inserts and deletes cannot bypass the restriction. The event-entry branch uses this constraint. Score storage is separate work.

## Run and review
Use Java 21 and start Docker Desktop, then run ./gradlew test from the repository folder. Integration tests use disposable PostgreSQL containers and the production initialization SQL.
Review this contract with the UI developer before connecting the frontend. No message has been sent and nothing has been pushed.

## Removing an event competitor
DELETE /tournaments/{tournamentId}/events/{eventId}/entries/{entryId} returns 204. Same access rules as adding entries: administrators, or the scorekeeper assigned to the event (others get 403 FORBIDDEN). CSRF header required.
- Posted (FINISHED) events return 409 EVENT_POSTED and nothing changes.
- Unknown entry, or an entry belonging to another event: 404 EVENT_ENTRY_NOT_FOUND.
- Deletes the entry and its rows in event_entry_scores in one transaction. The tournament registration and the competitor's entries in other events are kept.
- Sets events.calculations_outdated = true so any draft calculation is known to be stale.
- Re-adding is governed by the existing entry rules (SETUP only). It creates a new entry id with no scores.
Existing databases: apply docs/event-entry-removal-existing-database.sql once.
