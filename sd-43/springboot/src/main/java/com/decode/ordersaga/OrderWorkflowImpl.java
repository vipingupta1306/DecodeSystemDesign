package com.decode.ordersaga;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Saga;
import io.temporal.workflow.Workflow;

import java.time.Duration;

/** SOLUTION: the saga. Do each step; register its undo; if a later step fails, run the undos in reverse. */
public class OrderWorkflowImpl implements OrderWorkflow {

    static int stepTimeoutSeconds = 5, maxAttempts = 3, initialBackoffSeconds = 1;   // set from application.properties

    private final OrderActivities steps = Workflow.newActivityStub(OrderActivities.class,
            ActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofSeconds(stepTimeoutSeconds))
                    .setRetryOptions(RetryOptions.newBuilder()
                            .setMaximumAttempts(maxAttempts)
                            .setInitialInterval(Duration.ofSeconds(initialBackoffSeconds))
                            .build())
                    .build());

    @Override
    public String placeOrder(String orderId, int amount) {
        Saga saga = new Saga(new Saga.Options.Builder().setParallelCompensation(false).build());
        try {
            steps.reserveStock(orderId);
            saga.addCompensation(steps::releaseStock, orderId);

            steps.chargePayment(orderId, amount);
            saga.addCompensation(steps::refundPayment, orderId, amount);

            steps.bookCourier(orderId);
            return "CONFIRMED";
        } catch (ActivityFailure e) {
            saga.compensate();          // refund, then release stock (reverse order)
            return "CANCELLED and money refunded";
        }
    }
}
