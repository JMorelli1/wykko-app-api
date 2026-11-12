CREATE TABLE users (
   id BIGSERIAL PRIMARY KEY,
   first_name VARCHAR(100),
   last_name VARCHAR(100),
   email VARCHAR(255) UNIQUE NOT NULL,
   account_role VARCHAR(32) NOT NULL DEFAULT 'SCOREKEEPER' CHECK (account_role IN ('ADMIN', 'SCOREKEEPER')),
   password_hash VARCHAR(255),
   demo_account BOOLEAN NOT NULL DEFAULT FALSE,
   created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE tournaments (
   id BIGSERIAL PRIMARY KEY,
   name VARCHAR(255) NOT NULL,
   venue VARCHAR(255) NOT NULL,
   start_timestamp TIMESTAMPTZ NOT NULL,
   created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
   -- Backstop behind the service's validation, in case anything ever bypasses the API.
   CONSTRAINT tournaments_name_not_blank CHECK (btrim(name) <> ''),
   CONSTRAINT tournaments_venue_not_blank CHECK (btrim(venue) <> '')
);

CREATE TABLE events (
    id BIGSERIAL PRIMARY KEY,
    tournament_id BIGINT NOT NULL REFERENCES tournaments(id),
    name VARCHAR(255) NOT NULL CHECK (btrim(name) <> ''),
    status VARCHAR(255) NOT NULL DEFAULT 'SETUP' CHECK (status = 'SETUP'),
    scorekeeper_id BIGINT REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX events_tournament_id_idx ON events(tournament_id);
