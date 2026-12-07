/*
 * Video 41: ZooKeeper & etcd as coordination services (Decode System Design)
 * PROBLEM:  every team builds its own lock (database row): never released if the holder dies, constant polling.
 * SOLUTION: ZooKeeper (via Curator): ephemeral + sequential nodes, watches, a fencing number for free.
 * Run: mvn spring-boot:run   (starts a real 3-server ZooKeeper ensemble in-process for the demo)
 */
package com.decode.coord;

import com.decode.coord.problem.DbRowLock;
import org.apache.curator.test.TestingCluster;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.io.InputStream;

public class CoordinationApplication {

    public static void main(String[] args) throws Exception {
        Properties p = new Properties();
        try (InputStream in = CoordinationApplication.class.getResourceAsStream("/application.properties")) { p.load(in); }
        problem();
        try (TestingCluster zk = new TestingCluster(3)) {          // demo only: real 3-server ensemble
            zk.start();
            waitUntilReady(zk.getConnectString());                  // demo only: wait until the 3 servers have a majority
            solution(zk.getConnectString(), Integer.parseInt(p.getProperty("zookeeper.session-timeout-ms")),
                    Integer.parseInt(p.getProperty("zookeeper.connection-timeout-ms")), p.getProperty("zookeeper.lock-path"));
        }
        System.exit(0);
    }

    static void waitUntilReady(String connect) throws Exception {
        for (int i = 0; i < 60; i++) {
            try (var probe = org.apache.curator.framework.CuratorFrameworkFactory.newClient(connect, 3000, 3000, new org.apache.curator.retry.RetryOneTime(100))) {
                probe.start();
                probe.blockUntilConnected(3, TimeUnit.SECONDS);
                probe.create().orSetData().forPath("/ready", new byte[0]);
                return;
            } catch (Exception e) { Thread.sleep(300); }
        }
    }

    static void problem() throws Exception {
        DbRowLock lock = new DbRowLock("jdbc:h2:mem:locks;DB_CLOSE_DELAY=-1");
        System.out.println("PROBLEM  team A takes the database-row lock, then its service crashes (never unlocks)");
        lock.tryLock("service-A");
        List<Thread> waiters = new ArrayList<>();
        for (String w : List.of("service-B", "service-C", "service-D")) {
            Thread t = new Thread(() -> {
                try { for (int i = 0; i < 20; i++) { if (lock.tryLock(w)) return; Thread.sleep(100); } } catch (Exception e) { }
            });
            t.start(); waiters.add(t);
        }
        for (Thread t : waiters) t.join();
        System.out.println("PROBLEM  3 waiters asked the database " + lock.queries.get() + " times in 2 seconds and the lock is still stuck");
        System.out.println("PROBLEM  with 40 services polling every 100 ms: 400 queries per second just to ask 'is it free yet?'");
    }

    static void solution(String connect, int sessionMs, int connectionMs, String path) throws Exception {
        System.out.println("SOLUTION ZooKeeper ensemble: 3 servers, majority 2");
        CoordinationClient a = new CoordinationClient("service-A", connect, sessionMs, connectionMs, path);
        CoordinationClient b = new CoordinationClient("service-B", connect, sessionMs, connectionMs, path);
        CoordinationClient c = new CoordinationClient("service-C", connect, sessionMs, connectionMs, path);

        long tokenA = a.acquire(5);
        System.out.println("SOLUTION service-A holds the lock, fencing token " + tokenA);
        Thread tb = waiter(b), tc = waiter(c);
        tb.start(); Thread.sleep(500); tc.start(); Thread.sleep(500);
        System.out.println("SOLUTION waiting line (each node is ephemeral, each waiter watches only the node before it): " + a.waitingLine().stream().map(n -> n.substring(n.lastIndexOf('/') + 1).replaceAll(".*-lock-", "lock-")).toList());

        System.out.println("SOLUTION service-A crashes without unlocking (session ends)");
        long t0 = System.currentTimeMillis();
        a.crash();
        tb.join();
        System.out.println("SOLUTION service-B got the lock " + (System.currentTimeMillis() - t0) + " ms after the crash, nobody polled");
        tc.join();
        b.close(); c.close();
    }

    static Thread waiter(CoordinationClient cl) {
        return new Thread(() -> {
            try {
                long token = cl.acquire(30);
                System.out.println("SOLUTION " + cl.name() + " holds the lock, fencing token " + token + " (higher than the previous holder)");
                Thread.sleep(300);
                cl.release();
            } catch (Exception e) { e.printStackTrace(); }
        });
    }
}
