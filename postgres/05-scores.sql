CREATE TABLE scores (
    id BIGSERIAL PRIMARY KEY,
    event_id BIGINT NOT NULL REFERENCES events(id),
    event_entry_id BIGINT NOT NULL,
    scorekeeper_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    judge_chair_number INT NOT NULL CHECK (judge_chair_number > 0),
    score NUMERIC(5, 3) NOT NULL CHECK (score BETWEEN 0 AND 10),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_scores_event_entry FOREIGN KEY (event_entry_id, event_id)
        REFERENCES event_entries(id, event_id) ON DELETE CASCADE,
    CONSTRAINT uk_scores_entry_chair UNIQUE (event_entry_id, judge_chair_number),
    CONSTRAINT uk_scores_event_chair_score UNIQUE (event_id, judge_chair_number, score)
);

CREATE INDEX scores_scorekeeper_id_idx ON scores(scorekeeper_id);
