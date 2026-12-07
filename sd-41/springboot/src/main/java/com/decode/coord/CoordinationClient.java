package com.decode.coord;

import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.framework.recipes.locks.InterProcessMutex;
import org.apache.curator.framework.state.ConnectionState;
import org.apache.curator.retry.ExponentialBackoffRetry;

import java.util.List;
import java.util.concurrent.TimeUnit;

/** SOLUTION: one ready-made lock from the coordination service. Every service uses the same few lines. */
public class CoordinationClient implements AutoCloseable {

    private final String name;
    private final CuratorFramework zk;
    private final InterProcessMutex lock;

    public CoordinationClient(String name, String connect, int sessionMs, int connectionMs, String lockPath) {
        this.name = name;
        this.zk = CuratorFrameworkFactory.builder()
                .connectString(connect)
                .sessionTimeoutMs(sessionMs)                 // holder silent this long: its lock node is deleted
                .connectionTimeoutMs(connectionMs)
                .retryPolicy(new ExponentialBackoffRetry(500, 3))
                .build();
        // if the connection is SUSPENDED or LOST we may not hold the lock any more: stop work
        zk.getConnectionStateListenable().addListener((c, state) -> {
            if (state == ConnectionState.SUSPENDED || state == ConnectionState.LOST)
                System.out.printf("SOLUTION %s: connection %s -> stop the work, the lock may be gone%n", name, state);
        });
        zk.start();
        this.lock = new InterProcessMutex(zk, lockPath);
    }

    /** blocks until we hold the lock; returns the fencing token (sequence number of our lock node) */
    public long acquire(long waitSeconds) throws Exception {
        if (!lock.acquire(waitSeconds, TimeUnit.SECONDS)) return -1;
        List<String> holders = List.copyOf(lock.getParticipantNodes());          // first = the holder = us
        String node = holders.get(0);
        return Long.parseLong(node.substring(node.length() - 10));
    }

    public void release() throws Exception { lock.release(); }

    public List<String> waitingLine() throws Exception { return List.copyOf(lock.getParticipantNodes()); }

    public String name() { return name; }

    /** simulates a crash: the session ends, nothing calls release() */
    public void crash() { zk.close(); }

    @Override public void close() { zk.close(); }
}
