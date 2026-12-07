CREATE TABLE IF NOT EXISTS loyalty_points (user_name VARCHAR(20) PRIMARY KEY, points INT NOT NULL);
-- SOLUTION: the idempotent consumer. One row per event already handled.
CREATE TABLE IF NOT EXISTS processed_event (event_id VARCHAR(40) PRIMARY KEY, processed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP);
