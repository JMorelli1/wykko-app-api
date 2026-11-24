-- Run once on an existing database with the events and rings tables before starting the updated API.
BEGIN;

ALTER TABLE events
    ADD COLUMN ring_id BIGINT,
    ADD CONSTRAINT uk_events_ring UNIQUE (ring_id),
    ADD CONSTRAINT fk_events_ring FOREIGN KEY (ring_id, tournament_id)
        REFERENCES rings(id, tournament_id) ON DELETE SET NULL (ring_id);

COMMIT;
