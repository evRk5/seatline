CREATE TABLE shows (id bigint PRIMARY KEY, title text NOT NULL);
CREATE TABLE holds (
 id uuid PRIMARY KEY, owner_id text NOT NULL, request_key uuid NOT NULL,
 show_id bigint NOT NULL REFERENCES shows, seats text[] NOT NULL,
 expires_at timestamptz NOT NULL, confirmed boolean NOT NULL DEFAULT false,
 UNIQUE(owner_id,request_key)
);
CREATE TABLE inventory (
 show_id bigint REFERENCES shows, seat text NOT NULL,
 hold_id uuid REFERENCES holds, PRIMARY KEY(show_id,seat)
);
CREATE TABLE outbox (
 booking uuid PRIMARY KEY REFERENCES holds, created_at timestamptz NOT NULL DEFAULT now(),
 published boolean NOT NULL DEFAULT false
);
CREATE INDEX pending_outbox ON outbox(created_at) WHERE NOT published;
CREATE TABLE tickets (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(), booking uuid NOT NULL REFERENCES holds,
 seat text NOT NULL, UNIQUE(booking,seat)
);
