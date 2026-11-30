-- Raw judge scores for an event entry. The foreign key is restrictive (NO ACTION) on purpose:
-- entries must be removed through the API, which deletes their scores first.
CREATE TABLE IF NOT EXISTS event_entry_scores (
    id BIGSERIAL PRIMARY KEY,
    event_entry_id BIGINT NOT NULL REFERENCES event_entries(id),
    judge_number INT NOT NULL CHECK (judge_number > 0),
    score NUMERIC(5,2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_event_entry_scores_entry_judge UNIQUE (event_entry_id, judge_number)
);
