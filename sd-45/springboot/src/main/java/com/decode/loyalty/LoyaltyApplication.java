/*
 * Video 45: Delivery Guarantees (Decode System Design)
 * PROBLEM:  commit the offset before the work = a crash loses an order (at-most-once);
 *           commit after the work = a crash gives the points twice (at-least-once).
 * SOLUTION: exactly-once effect = at-least-once delivery (Kafka, ack after work, idempotent producer)
 *           + idempotent consumer (processed_event table in the same DB transaction).
 * Run: mvn spring-boot:run   (starts a real Kafka broker in-process for the demo)
 */
package com.decode.loyalty;

import com.decode.loyalty.problem.HandMadeConsumer;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;

import java.util.concurrent.TimeUnit;

@SpringBootApplication
public class LoyaltyApplication implements CommandLineRunner {

    private final KafkaTemplate<String, String> kafka;
    private final OrderPlacedListener listener;
    private final LoyaltyService loyalty;
    private final KafkaListenerEndpointRegistry registry;

    public LoyaltyApplication(KafkaTemplate<String, String> kafka, OrderPlacedListener listener,
                              LoyaltyService loyalty, KafkaListenerEndpointRegistry registry) {
        this.kafka = kafka; this.listener = listener; this.loyalty = loyalty; this.registry = registry;
    }

    public static void main(String[] args) {
        EmbeddedKafkaKraftBroker broker = new EmbeddedKafkaKraftBroker(1, 1, "order-placed");   // demo only
        broker.afterPropertiesSet();
        System.setProperty("spring.kafka.bootstrap-servers", broker.getBrokersAsString());
        int code = 1;
        try { code = SpringApplication.exit(SpringApplication.run(LoyaltyApplication.class, args)); }
        finally { broker.destroy(); System.exit(code); }
    }

    @Override
    public void run(String... args) throws Exception {
        String brokers = System.getProperty("spring.kafka.bootstrap-servers");
        for (int i = 1; i <= 5; i++) kafka.send("order-placed", "order-200" + i, "Rahul").get();   // event id = key
        System.out.println("PRODUCER 5 order-placed events sent for Rahul (idempotent producer, acks=all). Correct total: 500 points");

        System.out.println("PROBLEM  at-most-once (commit first, then work), crash on order-2003:");
        int amo = HandMadeConsumer.run(brokers, "loyalty-at-most-once", true, "order-2003");
        System.out.println("PROBLEM  Rahul got " + amo + " points -> order-2003 LOST");

        System.out.println("PROBLEM  at-least-once (work first, then commit), crash on order-2003:");
        int alo = HandMadeConsumer.run(brokers, "loyalty-at-least-once", false, "order-2003");
        System.out.println("PROBLEM  Rahul got " + alo + " points -> order-2003 counted TWICE");

        System.out.println("SOLUTION at-least-once + idempotent consumer, same crash on order-2003:");
        listener.crashOnceAfterWork = "order-2003";
        registry.getListenerContainer("loyalty").start();
        listener.done.await(30, TimeUnit.SECONDS);
        System.out.println("SOLUTION Rahul got " + loyalty.points("Rahul") + " points -> every order counted exactly once");
        registry.stop();
    }
}
