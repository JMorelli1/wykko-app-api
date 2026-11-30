-- Apply once to databases created before event-entry removal.
ALTER TABLE events ADD COLUMN IF NOT EXISTS calculations_outdated BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS event_entry_scores (
    id BIGSERIAL PRIMARY KEY,
    event_entry_id BIGINT NOT NULL REFERENCES event_entries(id),
    judge_number INT NOT NULL CHECK (judge_number > 0),
    score NUMERIC(5,2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_event_entry_scores_entry_judge UNIQUE (event_entry_id, judge_number)
);

-- The EventStatus enum uses FINISHED, but the original CHECK only allowed COMPLETE. Align the database with the enum.
UPDATE events SET status = 'FINISHED' WHERE status = 'COMPLETE';
ALTER TABLE events DROP CONSTRAINT IF EXISTS events_status_check;
ALTER TABLE events ADD CONSTRAINT events_status_check CHECK (status IN ('SETUP', 'IN_PROGRESS', 'FINISHED'));
