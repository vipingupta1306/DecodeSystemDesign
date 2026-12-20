package com.decode.orderemail;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Stand-in for the email provider (SMTP / SendGrid / SES). On sale day it is slow: every email takes 2 seconds. */
@Component
public class EmailProvider {

    private final List<String> sent = new CopyOnWriteArrayList<>();
    private volatile long delayMs = 2000;

    public void send(String orderId) {
        sleep(delayMs);
        sent.add(orderId);
    }

    public List<String> sent() { return sent; }
    public void reset() { sent.clear(); }
    public void setDelayMs(long ms) { this.delayMs = ms; }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
