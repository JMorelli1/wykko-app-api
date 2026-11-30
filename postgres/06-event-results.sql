CREATE TABLE event_results (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id BIGINT NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    event_entry_id BIGINT NOT NULL,
    competitor_first_name VARCHAR(100) NOT NULL,
    competitor_last_name VARCHAR(100) NOT NULL,
    judge_count_at_calculation INTEGER NOT NULL
        CHECK (judge_count_at_calculation > 0 AND judge_count_at_calculation % 2 = 1),
    total_placement_points BIGINT NOT NULL
        CHECK (total_placement_points BETWEEN 0 AND 10::bigint * judge_count_at_calculation),
    avg_placement_points NUMERIC GENERATED ALWAYS AS
        (total_placement_points::numeric / judge_count_at_calculation) STORED,
    final_rank INTEGER CHECK (final_rank BETWEEN 1 AND 4),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_event_results_entry UNIQUE (event_id, event_entry_id),
    CONSTRAINT fk_event_results_entry FOREIGN KEY (event_entry_id, event_id)
        REFERENCES event_entries(id, event_id) ON DELETE CASCADE
);
