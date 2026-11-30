CREATE TABLE IF NOT EXISTS users (
   id BIGSERIAL PRIMARY KEY,
   first_name VARCHAR(100),
   last_name VARCHAR(100),
   email VARCHAR(255) UNIQUE NOT NULL,
   account_role VARCHAR(32) NOT NULL DEFAULT 'SCOREKEEPER' CHECK (account_role IN ('ADMIN', 'SCOREKEEPER')),
   password_hash VARCHAR(255),
   credential_version BIGINT NOT NULL DEFAULT 0,
   demo_account BOOLEAN NOT NULL DEFAULT FALSE,
   created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS tournaments (
   id BIGSERIAL PRIMARY KEY,
   name VARCHAR(255) NOT NULL,
   venue VARCHAR(255) NOT NULL,
   start_timestamp TIMESTAMPTZ NOT NULL,
   status VARCHAR(255) NOT NULL DEFAULT 'SETUP',
   created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
   -- Backstop behind the service's validation, in case anything ever bypasses the API.
   CONSTRAINT tournaments_name_not_blank CHECK (btrim(name) <> ''),
   CONSTRAINT tournaments_venue_not_blank CHECK (btrim(venue) <> ''),
   CONSTRAINT tournaments_status_check CHECK (status IN ('SETUP', 'ACTIVE', 'CLOSED'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_tournaments_active ON tournaments (status)
    WHERE status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS rings (
   id BIGSERIAL PRIMARY KEY,
   tournament_id BIGSERIAL NOT NULL,
   name VARCHAR(255) NOT NULL,
   location VARCHAR(255),
   created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
   UNIQUE (id, tournament_id),
   CONSTRAINT fk_rings_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id)
);

CREATE TABLE IF NOT EXISTS events (
    id BIGSERIAL PRIMARY KEY,
    tournament_id BIGINT NOT NULL,
    name VARCHAR(255) NOT NULL CHECK (btrim(name) <> ''),
    status VARCHAR(255) NOT NULL DEFAULT 'SETUP',
    result_state VARCHAR(9) CHECK (result_state IN ('DRAFT', 'PUBLISHED', 'STALE')),
    judge_count INT NOT NULL DEFAULT 3,
    ring_id BIGINT,
    scorekeeper_id BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id, tournament_id),
    CONSTRAINT fk_events_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id),
    CONSTRAINT fk_events_ring FOREIGN KEY (ring_id, tournament_id)
        REFERENCES rings(id, tournament_id) ON DELETE SET NULL (ring_id),
    CONSTRAINT fk_events_scorekeeper FOREIGN KEY (scorekeeper_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT judge_count_check CHECK (judge_count > 0 AND MOD(judge_count, 2) = 1),
    CONSTRAINT events_status_check CHECK (status IN ('SETUP', 'IN_PROGRESS', 'FINISHED')),
    CONSTRAINT events_scoring_ring_check CHECK (status = 'SETUP' OR ring_id IS NOT NULL)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_events_ring ON events (ring_id)
    WHERE ring_id IS NOT NULL AND status <> 'FINISHED';

CREATE TABLE IF NOT EXISTS competitors (
    id BIGSERIAL PRIMARY KEY,
    tournament_id BIGSERIAL NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id, tournament_id),
    CONSTRAINT competitor_first_name_not_blank CHECK (btrim(first_name) <> ''),
    CONSTRAINT competitor_last_name_not_blank CHECK (btrim(last_name) <> ''),
    CONSTRAINT fk_competitors_tournament FOREIGN KEY (tournament_id) REFERENCES tournaments(id) ON DELETE RESTRICT
);
