package com.decode.settlement.problem;

import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

import java.util.concurrent.TimeUnit;

/**
 * PROBLEM: the classic lock. SET key unique-id NX PX 2000.
 * It expires on its own, so a crashed worker cannot hold it forever. But the expiry is the trap:
 * a worker that is only paused wakes up and still thinks it holds the lock.
 */
public class PlainRedisLock {

    public static boolean tryLock(RedissonClient redis, String key, String workerId, long ttlMillis) {
        // this is exactly: SET key workerId NX PX ttl
        return redis.getBucket(key, StringCodec.INSTANCE).setIfAbsent(workerId, java.time.Duration.ofMillis(ttlMillis));
    }

    public static void unlockIfMine(RedissonClient redis, String key, String workerId) {
        var b = redis.getBucket(key, StringCodec.INSTANCE);
        if (workerId.equals(b.get())) b.delete();   // (real code does this check + delete in one Lua script)
    }
}
