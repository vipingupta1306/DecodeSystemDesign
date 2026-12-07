package com.decode.ordersaga;

import io.temporal.activity.ActivityInterface;

/** The steps of the order saga. Each step is a LOCAL transaction in one service, and each has an undo. */
@ActivityInterface
public interface OrderActivities {
    void reserveStock(String orderId);      // Inventory service
    void releaseStock(String orderId);      // compensation for reserveStock

    void chargePayment(String orderId, int amount);   // Payment service (outside gateway over HTTP)
    void refundPayment(String orderId, int amount);   // compensation for chargePayment

    void bookCourier(String orderId);       // Delivery service
}
