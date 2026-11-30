#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 || ! $1 =~ ^[1-9][0-9]*$ ]]; then
    printf 'Usage: %s EVENT_ID\n' "${0##*/}" >&2
    exit 2
fi

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
docker compose exec -T db sh -c \
    'exec psql -X -v ON_ERROR_STOP=1 -v "event_id=$1" -U "$POSTGRES_USER" -d "$POSTGRES_DB"' \
    sh "$1" <<'SQL'
SELECT set_config('wykko.seed_event_id', :'event_id', false) AS seed_event_id \gset

DO $seed$
DECLARE
    event_id_to_seed bigint := current_setting('wykko.seed_event_id')::bigint;
    target_event events%ROWTYPE;
    entry_count bigint;
    added_scores bigint;
BEGIN
    -- Lock the event row so API score changes wait until seeding finishes.
    SELECT * INTO target_event FROM events WHERE id = event_id_to_seed FOR NO KEY UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Event % does not exist.', event_id_to_seed;
    END IF;
    IF target_event.result_state = 'PUBLISHED' THEN
        RAISE EXCEPTION 'Event % has already been posted.', event_id_to_seed;
    END IF;
    IF target_event.ring_id IS NULL THEN
        RAISE EXCEPTION 'Assign a ring to event % before seeding scores.', event_id_to_seed;
    END IF;

    SELECT count(*) INTO entry_count FROM event_entries WHERE event_id = event_id_to_seed;
    IF entry_count = 0 THEN
        RAISE EXCEPTION 'Event % has no entries.', event_id_to_seed;
    END IF;
    IF entry_count > 10001 THEN
        RAISE EXCEPTION 'Event % has more entries than there are unique scores per chair.', event_id_to_seed;
    END IF;

    -- Number the missing entries and unused scores for each chair so each entry gets a distinct score.
    WITH missing AS (
        SELECT entry.id AS entry_id, chair,
               row_number() OVER (PARTITION BY chair ORDER BY entry.id) AS position
        FROM event_entries entry
        CROSS JOIN generate_series(1, target_event.judge_count) AS chairs(chair)
        WHERE entry.event_id = event_id_to_seed
          AND NOT EXISTS (
              SELECT 1 FROM scores saved
              WHERE saved.event_entry_id = entry.id AND saved.judge_chair_number = chair
          )
    ), available AS (
        SELECT chair, tick * 0.001 AS score,
               row_number() OVER (PARTITION BY chair ORDER BY random()) AS position
        FROM (SELECT DISTINCT chair FROM missing) AS needed_chairs
        CROSS JOIN generate_series(0, 10000) AS candidates(tick)
        WHERE NOT EXISTS (
            SELECT 1 FROM scores saved
            WHERE saved.event_id = event_id_to_seed AND saved.judge_chair_number = chair
              AND saved.score = tick * 0.001
        )
    )
    INSERT INTO scores (event_id, event_entry_id, judge_chair_number, score)
    SELECT event_id_to_seed, missing.entry_id, missing.chair, available.score
    FROM missing JOIN available USING (chair, position);

    GET DIAGNOSTICS added_scores = ROW_COUNT;
    IF added_scores > 0 THEN
        UPDATE events
        SET result_state = CASE WHEN result_state = 'DRAFT' THEN 'STALE' ELSE result_state END,
            status = CASE WHEN status = 'SETUP' THEN 'IN_PROGRESS' ELSE status END
        WHERE id = event_id_to_seed;
    END IF;
    RAISE NOTICE 'Added % score(s) for event % (% entries, % judges).',
        added_scores, event_id_to_seed, entry_count, target_event.judge_count;
END
$seed$;
SQL
