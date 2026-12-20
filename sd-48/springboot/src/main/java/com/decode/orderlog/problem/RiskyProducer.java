package com.decode.orderlog.problem;

import org.apache.kafka.clients.producer.ProducerConfig;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

import java.util.Map;

/** PROBLEM: acks=1, the leader alone says "saved". Used with a topic that has only 1 copy. */
public class RiskyProducer {

    public static KafkaTemplate<String, String> create(ProducerFactory<String, String> base) {
        Map<String, Object> props = new java.util.HashMap<>(base.getConfigurationProperties());
        props.put(ProducerConfig.ACKS_CONFIG, "1");
        props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, false);
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(props));
    }
}
