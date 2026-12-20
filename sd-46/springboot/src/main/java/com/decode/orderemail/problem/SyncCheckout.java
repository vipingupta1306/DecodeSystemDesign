package com.decode.orderemail.problem;

import com.decode.orderemail.EmailProvider;

/**
 * PROBLEM 1: checkout calls the email provider directly and waits for it.
 * Payment and stock are already done, but the customer still sees a spinner
 * until the slow email provider answers.
 */
public class SyncCheckout {

    private final EmailProvider email;

    public SyncCheckout(EmailProvider email) { this.email = email; }

    public long placeOrder(String orderId) {
        long start = System.currentTimeMillis();
        // ... payment done, stock reserved ...
        email.send(orderId);                       // checkout WAITS here
        return System.currentTimeMillis() - start; // time the customer waited
    }
}
