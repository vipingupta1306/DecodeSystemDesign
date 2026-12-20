package com.decode.orderemail;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String ORDER_EMAILS = "order-emails";

    /** SOLUTION: a durable queue, survives a broker restart (messages are sent as persistent by default). */
    @Bean
    Queue orderEmails() {
        return QueueBuilder.durable(ORDER_EMAILS).build();
    }

    /** used only by PROBLEM 2 (autoAck worker) */
    @Bean
    Queue autoAckDemo() {
        return QueueBuilder.durable("order-emails-autoack-demo").build();
    }
}
