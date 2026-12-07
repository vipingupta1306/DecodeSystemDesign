-- SOLUTION: the key table. One row per Idempotency-Key.
CREATE TABLE IF NOT EXISTS idempotency_key (
    idem_key      VARCHAR(64) PRIMARY KEY,          -- unique: a second insert with the same key fails
    request_hash  VARCHAR(64) NOT NULL,             -- same key + different body = client bug, reject
    status        VARCHAR(16) NOT NULL,             -- IN_PROGRESS or COMPLETED
    response_code INT,
    response_body VARCHAR(500),
    created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_idem_created ON idempotency_key(created_at);
