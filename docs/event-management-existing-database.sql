-- Run once against an existing CK46 database before starting the updated API.
BEGIN;

CREATE TABLE events (
    id BIGSERIAL PRIMARY KEY,
    tournament_id BIGINT NOT NULL REFERENCES tournaments(id),
    name VARCHAR(255) NOT NULL CHECK (btrim(name) <> ''),
    status VARCHAR(255) NOT NULL DEFAULT 'SETUP' CHECK (status = 'SETUP'),
    scorekeeper_id BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX events_tournament_id_idx ON events(tournament_id);
COMMIT;
