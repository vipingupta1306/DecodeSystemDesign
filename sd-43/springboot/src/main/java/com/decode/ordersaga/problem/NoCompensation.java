package com.decode.ordersaga.problem;

import com.decode.ordersaga.ShopKartServices;

/** PROBLEM: three services called one after another, no undo. A failure in step 3 leaves steps 1 and 2 done. */
public class NoCompensation {
    public static String placeOrder(ShopKartServices s, String orderId, int amount) {
        try {
            s.reserveStock(orderId);
            s.chargePayment(orderId, amount);
            s.bookCourier(orderId);
            return "CONFIRMED";
        } catch (Exception e) {
            return "FAILED (" + e.getMessage() + ") and nothing undone";
        }
    }
}
