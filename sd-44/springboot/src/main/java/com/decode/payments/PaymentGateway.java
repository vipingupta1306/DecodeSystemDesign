package com.decode.payments;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Demo stand-in for the outside payment gateway (Razorpay / Stripe / bank). Like them, it accepts an idempotency key too. */
@Component
public class PaymentGateway {
    public final AtomicInteger charges = new AtomicInteger();
    public final AtomicInteger rupeesCharged = new AtomicInteger();
    public volatile long slowMillis = 0;                  // to simulate a slow network
    private final Map<String, String> seen = new ConcurrentHashMap<>();

    public String charge(String user, int amount, String idemKey) {
        if (idemKey != null && seen.containsKey(idemKey)) return seen.get(idemKey);   // gateway-side dedupe
        try { Thread.sleep(slowMillis); } catch (InterruptedException ignored) { }
        charges.incrementAndGet();
        rupeesCharged.addAndGet(amount);
        String paymentId = "pay_" + charges.get();
        if (idemKey != null) seen.put(idemKey, paymentId);
        return paymentId;
    }
}
