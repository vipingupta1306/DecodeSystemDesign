/*
 * Video 47: Pub/Sub & Fan-Out (Decode System Design)
 * PROBLEM:  5 services read "order placed" with the same group id (like one queue): each event reaches ONE service.
 * SOLUTION: Kafka topic, one group id per service: every service gets every event; a new service just subscribes.
 * Run: mvn spring-boot:run   (starts a real Kafka broker in-process for the demo)
 */
package com.decode.orderevents;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;

import java.util.List;

@SpringBootApplication
public class OrderEventsApplication implements CommandLineRunner {

    private static final List<String> SERVICES = List.of("email", "loyalty", "warehouse", "analytics", "fraud");

    private final KafkaTemplate<String, String> kafka;
    private final KafkaListenerEndpointRegistry listeners;
    private final Inbox inbox;

    public OrderEventsApplication(KafkaTemplate<String, String> kafka, KafkaListenerEndpointRegistry listeners, Inbox inbox) {
        this.kafka = kafka;
        this.listeners = listeners;
        this.inbox = inbox;
    }

    public static void main(String[] args) {
        EmbeddedKafkaKraftBroker broker = new EmbeddedKafkaKraftBroker(1, 1);   // demo only
        broker.afterPropertiesSet();
        System.setProperty("spring.kafka.bootstrap-servers", broker.getBrokersAsString());
        int code = 1;
        try {
            code = SpringApplication.exit(SpringApplication.run(OrderEventsApplication.class, args));
        } finally {
            broker.destroy();
            System.exit(code);
        }
    }

    @Override
    public void run(String... args) throws Exception {
        int orders = 10;

        // PROBLEM: same group id for all 5 services
        for (String s : SERVICES) listeners.getListenerContainer("shared-" + s).start();
        waitForAssignment(SERVICES.stream().map(s -> "shared-" + s).toList());
        publish("order-placed-shared", 4001, orders);
        waitFor(orders);
        System.out.printf("PROBLEM  %d orders published, 5 services in ONE group (like one queue):%n", orders);
        for (String s : SERVICES) System.out.printf("   %-10s received %2d of %d%n", s, inbox.count(s), orders);
        System.out.printf("PROBLEM  each order reached only 1 service: %d deliveries instead of %d%n", inbox.total(), orders * 5);
        for (String s : SERVICES) listeners.getListenerContainer("shared-" + s).stop();
        inbox.clear();

        // SOLUTION: one group id per service
        for (String s : SERVICES) listeners.getListenerContainer(s + "-service").start();
        waitForAssignment(SERVICES.stream().map(s -> s + "-service").toList());
        publish("order-placed", 5001, orders);
        waitFor(orders * 5);
        System.out.printf("SOLUTION %d orders published ONCE to topic order-placed, each service has its own group id:%n", orders);
        for (String s : SERVICES) System.out.printf("   %-10s received %2d of %d%n", s, inbox.count(s), orders);
        System.out.printf("SOLUTION %d deliveries: every service got every order%n", inbox.total());

        // a new service joins later and replays the history
        listeners.getListenerContainer("recommendation-service").start();
        for (int i = 0; i < 300 && inbox.count("recommendation") < orders; i++) Thread.sleep(100);
        System.out.printf("SOLUTION new recommendation service subscribed later, no change in the order service: received %d of %d old orders (auto-offset-reset=earliest)%n",
                inbox.count("recommendation"), orders);
    }

    private void publish(String topic, int firstOrder, int n) throws Exception {
        for (int i = 0; i < n; i++) {
            String id = "order-" + (firstOrder + i);
            kafka.send(topic, id, id).get();   // key = order id: all events of one order stay in order
        }
    }

    private void waitFor(int deliveries) throws InterruptedException {
        for (int i = 0; i < 300 && inbox.total() < deliveries; i++) Thread.sleep(100);
        Thread.sleep(1500);   // make sure nothing more arrives
    }

    private void waitForAssignment(List<String> ids) throws InterruptedException {
        for (int i = 0; i < 300; i++) {
            boolean ready = ids.stream().allMatch(id -> {
                var c = listeners.getListenerContainer(id);
                return c != null && c.getAssignedPartitions() != null;
            });
            if (ready) {
                // in a shared group the 5 members must finish dividing the partitions
                int assigned = ids.stream().mapToInt(id -> listeners.getListenerContainer(id).getAssignedPartitions().size()).sum();
                if (assigned >= 5) return;
            }
            Thread.sleep(100);
        }
    }
}
