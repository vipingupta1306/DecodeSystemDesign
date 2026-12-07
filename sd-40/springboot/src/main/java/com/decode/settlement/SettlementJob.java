package com.decode.settlement;

import org.redisson.api.RAtomicLong;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.util.concurrent.TimeUnit;

/** SOLUTION: Redisson lock (auto-expiring) + a fencing token, checked by the store. */
public class SettlementJob {

    private final RedissonClient redis;
    private final SettlementStore store;
    private final String lockName;
    private final long leaseSeconds;

    public SettlementJob(RedissonClient redis, SettlementStore store, String lockName, long leaseSeconds) {
        this.redis = redis; this.store = store; this.lockName = lockName; this.leaseSeconds = leaseSeconds;
    }

    /** @param pauseMillis simulates a long GC pause / frozen VM right after taking the lock */
    public void run(String worker, long pauseMillis) throws Exception {
        RLock lock = redis.getLock(lockName);
        // explicit lease time: the lock expires after leaseSeconds no matter what
        if (!lock.tryLock(0, leaseSeconds, TimeUnit.SECONDS)) {
            System.out.printf("SOLUTION %s: lock is taken, skipping this run%n", worker);
            return;
        }
        // the fencing token: a number that only ever goes up, one per lock grant
        RAtomicLong counter = redis.getAtomicLong(lockName + ":token");
        long token = counter.incrementAndGet();
        System.out.printf("SOLUTION %s: got the lock, fencing token %d%n", worker, token);
        try {
            if (pauseMillis > 0) { System.out.printf("SOLUTION %s: paused for %d ms (GC pause)%n", worker, pauseMillis); Thread.sleep(pauseMillis); }
            boolean ok = store.write(token, worker, "settlement for 1,200 merchants");
            System.out.printf("SOLUTION %s: write %s%n", worker, ok ? "accepted" : "rejected, I am an old lock holder, stop");
        } finally {
            try { lock.unlock(); } catch (IllegalMonitorStateException e) { /* lock already expired: not mine any more */ }
        }
    }
}
