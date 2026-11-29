#!/usr/bin/env bash
set -euo pipefail

# Run against the db service of the Compose project in this repository.
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
docker compose exec -T db sh -c 'exec psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' <<'SQL'
DO $seed$
DECLARE
    seed_name constant text := 'Wykko Demo Tournament (Seed)';
    tournament bigint;
    ring_ids bigint[] := '{}';
    scorekeeper_ids bigint[] := '{}';
    event_ids bigint[] := '{}';
    inserted_id bigint;
    competitor_number integer;
    entry_offset integer;
    entry_count integer := 0;
    first_names text[] := ARRAY[
        'Alex', 'Casey', 'Avery', 'Jordan', 'Morgan',
        'Taylor', 'Sam', 'Riley', 'Cameron', 'Jamie'
    ];
BEGIN
    -- Serialize seed runs so two invocations cannot create duplicate tournaments.
    PERFORM pg_advisory_xact_lock(hashtext(seed_name));
    IF EXISTS (SELECT 1 FROM tournaments WHERE name = seed_name) THEN
        RAISE NOTICE 'Tournament "%" already exists. Seed skipped.', seed_name;
        RETURN;
    END IF;

    INSERT INTO tournaments (name, venue, start_timestamp)
    VALUES (seed_name, 'Wykko Demo Arena', now() + interval '7 days')
    RETURNING id INTO tournament;

    FOR n IN 1..10 LOOP
        INSERT INTO rings (tournament_id, name, location)
        VALUES (tournament, 'Ring ' || n, 'Main floor')
        RETURNING id INTO inserted_id;
        ring_ids := array_append(ring_ids, inserted_id);
    END LOOP;

    FOR n IN 1..20 LOOP
        INSERT INTO users (first_name, last_name, email, account_role)
        VALUES (
            first_names[1 + (n - 1) % 10],
            'Scorekeeper ' || n,
            format('seed-scorekeeper-%s@wykko.example', n),
            'SCOREKEEPER'
        )
        RETURNING id INTO inserted_id;
        scorekeeper_ids := array_append(scorekeeper_ids, inserted_id);
    END LOOP;

    -- Each ring can be assigned to one event. Only the first ten events get a ring.
    FOR n IN 1..40 LOOP
        INSERT INTO events (tournament_id, name, status, judge_count, ring_id, scorekeeper_id)
        VALUES (
            tournament, 'Event ' || lpad(n::text, 2, '0'), 'SETUP', 3,
            ring_ids[n], scorekeeper_ids[1 + (n - 1) % 20]
        )
        RETURNING id INTO inserted_id;
        event_ids := array_append(event_ids, inserted_id);
    END LOOP;

    FOR competitor_number IN 1..250 LOOP
        INSERT INTO competitors (tournament_id, first_name, last_name)
        VALUES (
            tournament, first_names[1 + (competitor_number - 1) % 10],
            'Competitor ' || lpad(competitor_number::text, 3, '0')
        )
        RETURNING id INTO inserted_id;

        -- Enter every other competitor in one to three distinct events.
        IF competitor_number % 2 = 1 THEN
            FOR entry_offset IN 0..(competitor_number % 3) LOOP
                INSERT INTO event_entries (event_id, registration_id)
                VALUES (
                    event_ids[1 + ((competitor_number / 2) * 7 + entry_offset * 11) % 40],
                    inserted_id
                );
                entry_count := entry_count + 1;
            END LOOP;
        END IF;
    END LOOP;

    RAISE NOTICE 'Seeded tournament % with 40 events, 10 rings, 20 scorekeepers, and 250 competitors. Entered 125 competitors across % event entries.',
        tournament, entry_count;
END
$seed$;
SQL
