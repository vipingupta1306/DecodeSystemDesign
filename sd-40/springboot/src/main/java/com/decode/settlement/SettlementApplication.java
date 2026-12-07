/*
 * Video 40: Distributed Locks & Fencing (Decode System Design)
 * PROBLEM:  worker A pauses, its lock expires, worker B takes it, A wakes up and both write the settlement.
 * SOLUTION: Redis lock via Redisson + a fencing token that the store checks.
 * Run: mvn spring-boot:run   (starts a real redis-server process for the demo)
 */
package com.decode.settlement;

import com.decode.settlement.problem.PlainRedisLock;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import redis.embedded.RedisServer;

import java.util.concurrent.TimeUnit;

public class SettlementApplication {

    public static void main(String[] args) throws Exception {
        RedisServer server = RedisServer.newRedisServer().port(6390).build();   // demo only
        server.start();
        Config cfg = new Config();
        cfg.useSingleServer().setAddress("redis://127.0.0.1:6390");
        RedissonClient redis = Redisson.create(cfg);
        try {
            problem(redis);
            solution(redis);
        } finally {
            redis.shutdown();
            server.stop();
        }
        System.exit(0);
    }

    static void problem(RedissonClient redis) throws Exception {
        SettlementStore store = new SettlementStore();
        String key = "plain:daily-settlement";
        Thread a = new Thread(() -> {
            boolean got = PlainRedisLock.tryLock(redis, key, "worker-A", 2000);
            System.out.println("PROBLEM  worker-A: got the lock = " + got);
            sleep(3500);                                                    // GC pause longer than the lock lifetime
            System.out.println("PROBLEM  worker-A wakes up, still thinks it holds the lock, writes");
            store.writeWithoutToken("worker-A", "settlement for 1,200 merchants");
        });
        a.start();
        sleep(2600);                                                        // lock has expired by now
        boolean got = PlainRedisLock.tryLock(redis, key, "worker-B", 2000);
        System.out.println("PROBLEM  worker-B: got the lock = " + got + " (A's lock expired)");
        store.writeWithoutToken("worker-B", "settlement for 1,200 merchants");
        a.join();
        System.out.println("PROBLEM  settlement written " + store.written().size() + " times -> merchants paid twice: " + store.written());
    }

    static void solution(RedissonClient redis) throws Exception {
        SettlementStore store = new SettlementStore();
        SettlementJob job = new SettlementJob(redis, store, "lock:daily-settlement", 2);
        Thread a = new Thread(() -> { try { job.run("worker-A", 3500); } catch (Exception e) { e.printStackTrace(); } });
        a.start();
        sleep(2600);
        job.run("worker-B", 0);
        a.join();
        System.out.println("SOLUTION settlement written " + store.written().size() + " time: " + store.written());
    }

    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { throw new RuntimeException(e); } }
}
