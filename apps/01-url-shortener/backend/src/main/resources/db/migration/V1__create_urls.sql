-- Case-sensitive aliases, sequence allocation, and DB-enforced uniqueness.
CREATE SEQUENCE url_code_seq AS BIGINT START WITH 1000000000;
CREATE TABLE urls (
    short_code VARCHAR(40) COLLATE "C" PRIMARY KEY,
    long_url TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ,
    CONSTRAINT url_code_shape CHECK (short_code ~ '^[A-Za-z0-9_-]{3,40}$')
);
CREATE INDEX urls_expiry_idx ON urls(expires_at) WHERE expires_at IS NOT NULL;
