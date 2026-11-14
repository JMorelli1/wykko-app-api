-- Run this migration once on an already initialized database.
-- On a fresh Docker database, postgres executes this after 01-schema.sql.
CREATE TABLE IF NOT EXISTS competitor_registrations (
    id BIGSERIAL PRIMARY KEY,
    tournament_id BIGINT NOT NULL REFERENCES tournaments(id) ON DELETE RESTRICT,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    email VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT competitor_first_name_not_blank CHECK (btrim(first_name) <> ''),
    CONSTRAINT competitor_last_name_not_blank CHECK (btrim(last_name) <> '')
);
CREATE INDEX IF NOT EXISTS competitor_registrations_by_tournament
    ON competitor_registrations (tournament_id, last_name, first_name, id);
