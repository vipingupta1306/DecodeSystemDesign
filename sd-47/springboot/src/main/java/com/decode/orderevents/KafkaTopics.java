package com.decode.orderevents;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopics {

    /** SOLUTION: one topic for the event. Partitions = how many instances of ONE service can share the work. */
    @Bean
    NewTopic orderPlaced() {
        return TopicBuilder.name("order-placed").partitions(5).replicas(1)   // production: replicas(3)
                .config("retention.ms", String.valueOf(7L * 24 * 60 * 60 * 1000))  // keep 7 days: late subscribers can replay
                .build();
    }

    /** used only by the PROBLEM demo */
    @Bean
    NewTopic orderPlacedShared() {
        return TopicBuilder.name("order-placed-shared").partitions(5).replicas(1).build();
    }
}
