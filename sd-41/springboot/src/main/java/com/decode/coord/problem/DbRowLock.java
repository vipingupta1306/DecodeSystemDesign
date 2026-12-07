package com.decode.coord.problem;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * PROBLEM: the lock every team builds on its own: a row in a database table.
 * No automatic release when the holder dies, and everyone else has to keep asking.
 */
public class DbRowLock {
    private final Connection db;
    public final AtomicInteger queries = new AtomicInteger();

    public DbRowLock(String jdbcUrl) throws Exception {
        db = DriverManager.getConnection(jdbcUrl, "sa", "");
        db.createStatement().execute("CREATE TABLE IF NOT EXISTS lock_row(name VARCHAR(40) PRIMARY KEY, owner VARCHAR(40))");
        db.createStatement().execute("MERGE INTO lock_row KEY(name) VALUES('inventory-sync', NULL)");
    }

    public synchronized boolean tryLock(String owner) throws Exception {
        queries.incrementAndGet();
        try (PreparedStatement ps = db.prepareStatement("UPDATE lock_row SET owner = ? WHERE name = 'inventory-sync' AND owner IS NULL")) {
            ps.setString(1, owner);
            return ps.executeUpdate() == 1;
        }
    }
    // unlock(): UPDATE ... SET owner = NULL. If the holder crashes before this line, the row stays locked for ever.
}
