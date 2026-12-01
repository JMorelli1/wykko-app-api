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
Development rebuilds create a fresh database from the initialization scripts in `postgres/`. See the [Compose setup](../README.md#run-with-docker-compose-instead).

## Deletion
DELETE /tournaments/{tournamentId}/events/{eventId} returns 204. A missing tournament or an event outside the selected tournament returns 404.
A restrictive foreign key referencing the event makes deletion fail with 409 EVENT_DELETE_BLOCKED. Entry and score schemas must use non-deferrable foreign keys with NO ACTION or RESTRICT, so concurrent inserts and deletes cannot bypass the restriction. The event-entry branch uses this constraint. Score storage is separate work.

## Run and review
Use Java 21 and start Docker Desktop, then run ./gradlew test from the repository folder. Integration tests use disposable PostgreSQL containers and the production initialization SQL.
Review this contract with the UI developer before connecting the frontend. No message has been sent and nothing has been pushed.

## Removing an event competitor
DELETE /tournaments/{tournamentId}/events/{eventId}/entries/{entryId} returns 204. Same access rules as adding entries: administrators, or the scorekeeper assigned to the event (others get 403 FORBIDDEN). CSRF header required.
- While the event's results are posted (`PUBLISHED`), removal returns 409 EVENT_POSTED and nothing changes. Unpost first.
- Unknown entry, or an entry belonging to another event: 404 EVENT_ENTRY_NOT_FOUND.
- Deletes the entry. Its raw scores and calculated results are removed by the database cascade in the same transaction. The tournament registration and the competitor's entries in other events are kept.
- A draft calculation becomes `STALE`, so it must be recalculated before posting.
- Re-adding the competitor follows the existing entry rules (SETUP only). It creates a new entry id with no scores.
- No database migration is needed.
