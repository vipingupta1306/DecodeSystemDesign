package com.decode.orderlog;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import java.util.List;

@Configuration
public class KafkaTopics {

    /**
     * SOLUTION: 3 copies of every partition, a write counts only when at least 2 copies have it,
     * and a copy that fell behind can never become the leader.
     * (assignReplicas is only for the demo, so we know broker 1 is the leader. In production use .replicas(3).)
     */
    @Bean
    NewTopic orders() {
        return TopicBuilder.name("orders")
                .assignReplicas(0, List.of(1, 2, 0))
                .config("min.insync.replicas", "2")
                .config("unclean.leader.election.enable", "false")
                .build();
    }

    /** PROBLEM: only 1 copy, on broker 1 */
    @Bean
    NewTopic ordersRisky() {
        return TopicBuilder.name("orders-risky")
                .assignReplicas(0, List.of(1))
                .build();
    }

}
