package com.decode.ordersaga;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Demo stand-in for three real services (Inventory, Payment gateway, Delivery). */
public class ShopKartServices implements OrderActivities {

    public final Map<String, String> stock = new ConcurrentHashMap<>();
    public final Map<String, Integer> charged = new ConcurrentHashMap<>();
    public final AtomicInteger chargeCalls = new AtomicInteger();
    public volatile boolean courierDown = false;
    public volatile int courierFailuresLeft = 0;      // fail this many times, then work (a short glitch)

    private final String worker;
    public ShopKartServices(String worker) { this.worker = worker; }

    @Override public void reserveStock(String id) { stock.put(id, "RESERVED"); log("reserveStock  phone held for " + id); }
    @Override public void releaseStock(String id) { stock.put(id, "RELEASED"); log("releaseStock  UNDO: phone back on sale"); }

    @Override public void chargePayment(String id, int amount) {
        chargeCalls.incrementAndGet();
        charged.merge(id, amount, Integer::sum);
        log("chargePayment Rahul charged " + amount);
    }
    @Override public void refundPayment(String id, int amount) {
        charged.merge(id, -amount, Integer::sum);
        log("refundPayment UNDO: " + amount + " refunded to Rahul");
    }

    @Override public void bookCourier(String id) {
        if (courierDown) { log("bookCourier   courier service DOWN"); throw new IllegalStateException("courier service down"); }
        if (courierFailuresLeft > 0) { courierFailuresLeft--; log("bookCourier   timeout, will retry"); throw new IllegalStateException("timeout"); }
        log("bookCourier   courier booked");
    }

    private void log(String s) { System.out.println("   [" + worker + "] " + s); }
}
