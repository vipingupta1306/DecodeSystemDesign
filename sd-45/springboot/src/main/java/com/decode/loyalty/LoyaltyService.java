package com.decode.loyalty;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** SOLUTION: idempotent consumer. "Mark the event as done" and "give the points" commit together, or not at all. */
@Service
public class LoyaltyService {
    private final JdbcTemplate db;
    public LoyaltyService(JdbcTemplate db) { this.db = db; }

    /** returns false when this event was already handled (a redelivery) */
    @Transactional
    public boolean award(String eventId, String user, int points) {
        try {
            db.update("INSERT INTO processed_event(event_id) VALUES (?)", eventId);
        } catch (DuplicateKeyException seenBefore) {
            return false;                                     // duplicate: skip, but still ack it
        }
        db.update("MERGE INTO loyalty_points KEY(user_name) VALUES (?, COALESCE((SELECT points FROM loyalty_points WHERE user_name = ?), 0) + ?)",
                user, user, points);
        return true;
    }

    public int points(String user) {
        return db.query("SELECT points FROM loyalty_points WHERE user_name = ?", rs -> rs.next() ? rs.getInt(1) : 0, user);
    }
}
