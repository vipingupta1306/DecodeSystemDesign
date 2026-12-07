package com.decode.settlement;

import java.util.ArrayList;
import java.util.List;

/**
 * The resource the lock protects: the settlement file the bank picks up.
 * SOLUTION: it remembers the highest fencing token it has seen and rejects anything older.
 * (In a real database: UPDATE settlement SET ... , token = :t WHERE token < :t)
 */
public class SettlementStore {
    private long highestToken = 0;
    private final List<String> written = new ArrayList<>();

    public synchronized boolean write(long token, String worker, String content) {
        if (token < highestToken) {
            System.out.printf("SOLUTION store: REJECTED %s with token %d (already saw token %d)%n", worker, token, highestToken);
            return false;
        }
        highestToken = token;
        written.add(worker + " token " + token + ": " + content);
        return true;
    }

    /** the problem version: no token, everything is accepted */
    public synchronized void writeWithoutToken(String worker, String content) { written.add(worker + ": " + content); }

    public synchronized List<String> written() { return List.copyOf(written); }
}
