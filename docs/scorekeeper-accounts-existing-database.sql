BEGIN;

ALTER TABLE users ADD COLUMN IF NOT EXISTS credential_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE events DROP CONSTRAINT fk_events_scorekeeper;
ALTER TABLE events ADD CONSTRAINT fk_events_scorekeeper
    FOREIGN KEY (scorekeeper_id) REFERENCES users(id) ON DELETE SET NULL;

COMMIT;
