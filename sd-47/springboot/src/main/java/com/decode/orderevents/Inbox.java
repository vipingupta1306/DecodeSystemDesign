package com.decode.orderevents;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Demo only: remembers which service received which order. */
@Component
public class Inbox {
    private final Map<String, List<String>> got = new ConcurrentHashMap<>();

    public void record(String service, String orderId) {
        got.computeIfAbsent(service, s -> new CopyOnWriteArrayList<>()).add(orderId);
    }

    public int count(String service) { return got.getOrDefault(service, List.of()).size(); }
    public int total() { return got.values().stream().mapToInt(List::size).sum(); }
    public void clear() { got.clear(); }
}
