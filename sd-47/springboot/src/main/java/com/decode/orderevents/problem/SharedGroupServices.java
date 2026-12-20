package com.decode.orderevents.problem;

import com.decode.orderevents.Inbox;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * PROBLEM: all 5 services read the event like a QUEUE: same group id "order-services".
 * Kafka gives each event to only ONE member of a group, so each event reaches only one service.
 */
@Component
public class SharedGroupServices {

    private final Inbox inbox;

    public SharedGroupServices(Inbox inbox) { this.inbox = inbox; }

    @KafkaListener(id = "shared-email", groupId = "order-services", topics = "order-placed-shared", autoStartup = "false")
    void email(String orderId) { inbox.record("email", orderId); }

    @KafkaListener(id = "shared-loyalty", groupId = "order-services", topics = "order-placed-shared", autoStartup = "false")
    void loyalty(String orderId) { inbox.record("loyalty", orderId); }

    @KafkaListener(id = "shared-warehouse", groupId = "order-services", topics = "order-placed-shared", autoStartup = "false")
    void warehouse(String orderId) { inbox.record("warehouse", orderId); }

    @KafkaListener(id = "shared-analytics", groupId = "order-services", topics = "order-placed-shared", autoStartup = "false")
    void analytics(String orderId) { inbox.record("analytics", orderId); }

    @KafkaListener(id = "shared-fraud", groupId = "order-services", topics = "order-placed-shared", autoStartup = "false")
    void fraud(String orderId) { inbox.record("fraud", orderId); }
}
