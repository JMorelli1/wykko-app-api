CREATE TABLE event_entries (
    id BIGSERIAL PRIMARY KEY,
    event_id BIGINT NOT NULL REFERENCES events(id),
    registration_id BIGINT NOT NULL REFERENCES competitors(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_event_entries_id_event UNIQUE (id, event_id),
    CONSTRAINT uk_event_entries_event_registration
        UNIQUE (event_id, registration_id)
);

CREATE INDEX event_entries_event_id_idx
    ON event_entries(event_id);

CREATE INDEX event_entries_registration_id_idx
    ON event_entries(registration_id);
