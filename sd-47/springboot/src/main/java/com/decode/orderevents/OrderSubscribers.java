package com.decode.orderevents;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * SOLUTION: publish/subscribe. Every service has its OWN group id,
 * so every service gets its own copy of every "order placed" event.
 * (Run 3 instances of one service with the same group id to share that service's load.)
 */
@Component
public class OrderSubscribers {

    private final Inbox inbox;

    public OrderSubscribers(Inbox inbox) { this.inbox = inbox; }

    @KafkaListener(id = "email-service", groupId = "email-service", topics = "order-placed", autoStartup = "false")
    void email(String orderId) { inbox.record("email", orderId); }

    @KafkaListener(id = "loyalty-service", groupId = "loyalty-service", topics = "order-placed", autoStartup = "false")
    void loyalty(String orderId) { inbox.record("loyalty", orderId); }

    @KafkaListener(id = "warehouse-service", groupId = "warehouse-service", topics = "order-placed", autoStartup = "false")
    void warehouse(String orderId) { inbox.record("warehouse", orderId); }

    @KafkaListener(id = "analytics-service", groupId = "analytics-service", topics = "order-placed", autoStartup = "false")
    void analytics(String orderId) { inbox.record("analytics", orderId); }

    @KafkaListener(id = "fraud-service", groupId = "fraud-service", topics = "order-placed", autoStartup = "false")
    void fraud(String orderId) { inbox.record("fraud", orderId); }

    /** a NEW service, added weeks later: no change in the order service, it just subscribes */
    @KafkaListener(id = "recommendation-service", groupId = "recommendation-service", topics = "order-placed", autoStartup = "false")
    void recommendation(String orderId) { inbox.record("recommendation", orderId); }
}
