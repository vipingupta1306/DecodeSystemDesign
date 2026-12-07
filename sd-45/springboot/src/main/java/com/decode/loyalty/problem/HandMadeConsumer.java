package com.decode.loyalty.problem;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** PROBLEM: where you commit the offset decides what a crash does.
 *  commitFirst = true : commit, then work  -> crash loses the event      (at-most-once)
 *  commitFirst = false: work, then commit  -> crash repeats the event    (at-least-once, duplicates) */
public class HandMadeConsumer {

    public static int run(String brokers, String group, boolean commitFirst, String crashOn) {
        AtomicInteger points = new AtomicInteger();
        boolean crashed = false;
        for (int life = 1; life <= 2; life++) {                       // life 1 crashes, life 2 is the restart
            try (KafkaConsumer<String, String> c = consumer(brokers, group)) {
                c.subscribe(List.of("order-placed"));
                int empty = 0;
                while (empty < 15) {
                    var records = c.poll(Duration.ofMillis(200));
                    if (records.isEmpty()) { empty++; continue; }
                    for (ConsumerRecord<String, String> r : records) {
                        if (commitFirst) c.commitSync();
                        if (!crashed && r.key().equals(crashOn) && commitFirst) { crashed = true; throw new IllegalStateException("crash"); }
                        points.addAndGet(100);                                  // the work: +100 loyalty points
                        System.out.println("   [" + group + "] " + r.key() + " +100 points");
                        if (!crashed && r.key().equals(crashOn)) { crashed = true; throw new IllegalStateException("crash"); }
                        if (!commitFirst) c.commitSync();
                    }
                }
                break;
            } catch (IllegalStateException crash) {
                System.out.println("   [" + group + "] *** CRASH while handling " + crashOn + (commitFirst ? " (offset already committed)" : " (points given, offset not committed)") + " ***");
            }
        }
        return points.get();
    }

    private static KafkaConsumer<String, String> consumer(String brokers, String group) {
        return new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, brokers,
                ConsumerConfig.GROUP_ID_CONFIG, group,
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false,
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 1,
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
    }
}
