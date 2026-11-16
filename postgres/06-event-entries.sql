CREATE TABLE event_entries (
    id BIGSERIAL PRIMARY KEY,
    event_id BIGINT NOT NULL REFERENCES events(id),
    registration_id BIGINT NOT NULL REFERENCES competitor_registrations(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_event_entries_event_registration
        UNIQUE (event_id, registration_id)
);

CREATE INDEX event_entries_event_id_idx
    ON event_entries(event_id);

CREATE INDEX event_entries_registration_id_idx
    ON event_entries(registration_id);