package com.decode.loyalty;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.concurrent.CountDownLatch;

/** SOLUTION: at-least-once delivery (ack after the work) + idempotent consumer = the effect happens exactly once. */
@Component
public class OrderPlacedListener {
    private final LoyaltyService loyalty;
    public volatile String crashOnceAfterWork = null;          // demo: crash after the DB commit, before the ack
    public final CountDownLatch done = new CountDownLatch(5);

    public OrderPlacedListener(LoyaltyService loyalty) { this.loyalty = loyalty; }

    @KafkaListener(id = "loyalty", topics = "order-placed", autoStartup = "false")
    public void onOrderPlaced(ConsumerRecord<String, String> event) {
        String eventId = event.key();                           // every event carries a unique id
        boolean firstTime = loyalty.award(eventId, event.value(), 100);
        System.out.println("   [loyalty-service] " + eventId + (firstTime ? " +100 points" : " already handled, skipped (duplicate)"));
        if (eventId.equals(crashOnceAfterWork)) {
            crashOnceAfterWork = null;
            System.out.println("   [loyalty-service] *** CRASH after the work, before the ack: Kafka will deliver " + eventId + " again ***");
            throw new IllegalStateException("crash before ack");
        }
        done.countDown();
    }
}
