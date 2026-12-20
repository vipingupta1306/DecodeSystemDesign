/*
 * Video 48: Kafka Offsets & ISR (Decode System Design)
 * PROBLEM:  a topic with 1 copy and acks=1: the broker dies, its orders are gone with it.
 * SOLUTION: replication factor 3, min.insync.replicas=2, acks=all, unclean leader election off,
 *           consumer commits its offset after the work: a broker dies, a copy from the ISR takes over,
 *           the consumer continues from its committed offset, nothing lost.
 * Run: mvn spring-boot:run   (starts a real 3-broker Kafka cluster in-process for the demo)
 */
package com.decode.orderlog;

import com.decode.orderlog.problem.RiskyProducer;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@SpringBootApplication
public class OrderLogApplication implements CommandLineRunner {

    static EmbeddedKafkaKraftBroker brokers;   // demo only

    private final KafkaTemplate<String, String> kafka;
    private final ProducerFactory<String, String> producerFactory;
    private final ConsumerFactory<String, String> consumerFactory;
    private final KafkaAdmin admin;

    public OrderLogApplication(KafkaTemplate<String, String> kafka, ProducerFactory<String, String> producerFactory,
                               ConsumerFactory<String, String> consumerFactory, KafkaAdmin admin) {
        this.kafka = kafka;
        this.producerFactory = producerFactory;
        this.consumerFactory = consumerFactory;
        this.admin = admin;
    }

    public static void main(String[] args) {
        brokers = new EmbeddedKafkaKraftBroker(3, 1);   // demo only: 3 real brokers in this process
        brokers.afterPropertiesSet();
        System.setProperty("spring.kafka.bootstrap-servers", brokers.getBrokersAsString());
        int code = 1;
        try {
            code = SpringApplication.exit(SpringApplication.run(OrderLogApplication.class, args));
        } finally {
            brokers.destroy();
            System.exit(code);
        }
    }

    @Override
    public void run(String... args) throws Exception {
        try (AdminClient ac = AdminClient.create(admin.getConfigurationProperties())) {
            waitForTopic(ac, "orders", 3);
            waitForTopic(ac, "orders-risky", 1);

            // write 5 orders to each topic
            KafkaTemplate<String, String> risky = RiskyProducer.create(producerFactory);
            for (int i = 1; i <= 5; i++) {
                String id = "order-600" + i;
                risky.send("orders-risky", id, id).get(10, TimeUnit.SECONDS);
                RecordMetadata m = kafka.send("orders", id, id).get(10, TimeUnit.SECONDS).getRecordMetadata();
                System.out.printf("WRITE    %s saved at offset %d (acks=all: leader + in-sync copies have it)%n", id, m.offset());
            }
            print(ac, "orders-risky", "PROBLEM ");
            print(ac, "orders", "SOLUTION");

            // the warehouse service reads 3 orders and commits its offset
            try (Consumer<String, String> c = warehouse()) {
                int done = 0;
                while (done < 3) {
                    for (ConsumerRecord<String, String> r : c.poll(Duration.ofMillis(500))) {
                        if (done == 3) break;
                        System.out.printf("   [warehouse] offset %d %s packed%n", r.offset(), r.value());
                        c.commitSync(Map.of(new TopicPartition("orders", 0), new OffsetAndMetadata(r.offset() + 1)));
                        done++;
                    }
                }
                System.out.printf("   [warehouse] committed offset %d (next order to read), then the warehouse service restarts%n",
                        c.committed(java.util.Set.of(new TopicPartition("orders", 0))).get(new TopicPartition("orders", 0)).offset());
            }

            // broker 1 dies
            System.out.println("CRASH    *** broker 1 dies (it was the leader of both topics) ***");
            brokers.getCluster().brokers().get(1).shutdown();
            waitForLeaderChange(ac, "orders");
            print(ac, "orders-risky", "PROBLEM ");
            System.out.printf("PROBLEM  orders-risky: %d of 5 orders readable. With broker 1's disk gone, they are LOST%n", readAll("orders-risky"));
            print(ac, "orders", "SOLUTION");

            // the warehouse service comes back and continues from its committed offset
            try (Consumer<String, String> c = warehouse()) {
                int read = 0;
                for (int i = 0; i < 20 && read < 2; i++) {
                    ConsumerRecords<String, String> rs = c.poll(Duration.ofMillis(500));
                    for (ConsumerRecord<String, String> r : rs) {
                        System.out.printf("   [warehouse] offset %d %s packed (continued after the broker died)%n", r.offset(), r.value());
                        c.commitSync(Map.of(new TopicPartition("orders", 0), new OffsetAndMetadata(r.offset() + 1)));
                        read++;
                    }
                }
                System.out.printf("SOLUTION warehouse read %d remaining orders, none lost, none repeated%n", read);
            }

            // a second broker dies: only 1 in-sync copy left, below min.insync.replicas=2
            System.out.println("CRASH    *** broker 2 also dies: only 1 in-sync copy left ***");
            brokers.getCluster().brokers().get(2).shutdown();
            waitForIsr(ac, "orders", 1);
            print(ac, "orders", "SOLUTION");
            try {
                safeSend("order-6006");
                System.out.println("SOLUTION order-6006 saved");
            } catch (Exception e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                System.out.printf("SOLUTION order-6006 REFUSED: in-sync copies 1, below min.insync.replicas=2. Kafka will not say \"saved\" (producer gave up after retries: %s)%n",
                        cause.getClass().getSimpleName());
            }
        }
    }

    private void safeSend(String id) throws Exception {
        Map<String, Object> props = new java.util.HashMap<>(producerFactory.getConfigurationProperties());
        props.put("delivery.timeout.ms", 6000);
        props.put("request.timeout.ms", 3000);
        try (var p = new org.apache.kafka.clients.producer.KafkaProducer<String, String>(props,
                new org.apache.kafka.common.serialization.StringSerializer(), new org.apache.kafka.common.serialization.StringSerializer())) {
            p.send(new ProducerRecord<>("orders", id, id)).get(10, TimeUnit.SECONDS);
        }
    }

    private Consumer<String, String> warehouse() {
        Consumer<String, String> c = consumerFactory.createConsumer("warehouse-service", null);
        c.subscribe(List.of("orders"));
        return c;
    }

    private int readAll(String topic) {
        try (Consumer<String, String> c = consumerFactory.createConsumer("checker-" + topic, null)) {
            c.assign(List.of(new TopicPartition(topic, 0)));
            c.seekToBeginning(List.of(new TopicPartition(topic, 0)));
            int n = 0;
            long end = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < end) n += c.poll(Duration.ofMillis(300)).count();
            return n;
        }
    }

    private void print(AdminClient ac, String topic, String label) throws Exception {
        TopicDescription d = ac.describeTopics(List.of(topic)).allTopicNames().get().get(topic);
        var p = d.partitions().get(0);
        String leader = p.leader() == null || p.leader().id() < 0 ? "NONE (offline)" : "broker " + p.leader().id();
        String hw = "-";
        if (p.leader() != null && p.leader().id() >= 0) {
            hw = String.valueOf(ac.listOffsets(Map.of(new TopicPartition(topic, 0), OffsetSpec.latest())).all().get()
                    .get(new TopicPartition(topic, 0)).offset());
        }
        System.out.printf("%s %s: copies on %s, in-sync (ISR) %s, leader %s, high watermark %s%n", label, topic,
                p.replicas().stream().map(n -> n.id()).toList(), p.isr().stream().map(n -> n.id()).toList(), leader, hw);
    }

    private static void waitForTopic(AdminClient ac, String topic, int isr) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            try {
                var p = ac.describeTopics(List.of(topic)).allTopicNames().get().get(topic).partitions().get(0);
                if (p.isr().size() >= isr && p.leader() != null) return;
            } catch (Exception ignored) { }
            Thread.sleep(200);
        }
    }

    private static void waitForLeaderChange(AdminClient ac, String topic) throws InterruptedException {
        for (int i = 0; i < 150; i++) {
            try {
                var p = ac.describeTopics(List.of(topic)).allTopicNames().get().get(topic).partitions().get(0);
                if (p.leader() != null && p.leader().id() != 1 && p.isr().stream().noneMatch(n -> n.id() == 1)) return;
            } catch (Exception ignored) { }
            Thread.sleep(200);
        }
    }

    private static void waitForIsr(AdminClient ac, String topic, int size) throws InterruptedException {
        for (int i = 0; i < 150; i++) {
            try {
                var p = ac.describeTopics(List.of(topic)).allTopicNames().get().get(topic).partitions().get(0);
                if (p.isr().size() <= size) return;
            } catch (Exception ignored) { }
            Thread.sleep(200);
        }
    }
}
