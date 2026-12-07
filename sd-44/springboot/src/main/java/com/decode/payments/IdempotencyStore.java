package com.decode.payments;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;

/** SOLUTION: the key table. The database's unique key decides who is first; everyone else reads the saved answer. */
@Component
public class IdempotencyStore {
    private final JdbcTemplate db;
    @Value("${idempotency.window-hours}") int windowHours;
    @Value("${idempotency.in-progress-timeout-seconds}") int inProgressTimeout;

    public IdempotencyStore(JdbcTemplate db) { this.db = db; }

    /** true = this request is the first with this key and must do the work. */
    public boolean tryStart(String key, String requestHash) {
        try {
            db.update("INSERT INTO idempotency_key(idem_key, request_hash, status) VALUES (?, ?, 'IN_PROGRESS')", key, requestHash);
            return true;                      // Postgres: INSERT ... ON CONFLICT (idem_key) DO NOTHING, then check the row count
        } catch (DuplicateKeyException alreadyThere) {
            return false;
        }
    }

    public Map<String, Object> find(String key) {
        return db.queryForMap("SELECT * FROM idempotency_key WHERE idem_key = ?", key);
    }

    public void complete(String key, int code, String body) {
        db.update("UPDATE idempotency_key SET status = 'COMPLETED', response_code = ?, response_body = ? WHERE idem_key = ?", code, body, key);
    }

    public void forget(String key) { db.update("DELETE FROM idempotency_key WHERE idem_key = ? AND status = 'IN_PROGRESS'", key); }

    /** the dedupe window: keys older than 24 h are removed every hour */
    @Scheduled(fixedRate = 3_600_000)
    public void cleanup() {
        db.update("DELETE FROM idempotency_key WHERE created_at < DATEADD('HOUR', ?, CURRENT_TIMESTAMP)", -windowHours);
    }
}
