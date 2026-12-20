package com.decode.orderemail.problem;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.GetResponse;

import java.nio.charset.StandardCharsets;

/**
 * PROBLEM 2: a queue, but the worker uses autoAck=true.
 * The broker deletes the message the moment it is handed out.
 * If the worker crashes before sending the email, the email is gone for ever.
 */
public class AutoAckWorker {

    public static String takeAndCrash(String host, int port, String queue) throws Exception {
        ConnectionFactory f = new ConnectionFactory();
        f.setHost(host);
        f.setPort(port);
        try (Connection c = f.newConnection(); Channel ch = c.createChannel()) {
            GetResponse msg = ch.basicGet(queue, true);           // autoAck = true: "done" BEFORE the work
            String orderId = new String(msg.getBody(), StandardCharsets.UTF_8);
            // *** worker crashes here, before email.send(orderId) ***
            return orderId;
        }
    }

    public static long messagesLeft(String host, int port, String queue) throws Exception {
        ConnectionFactory f = new ConnectionFactory();
        f.setHost(host);
        f.setPort(port);
        try (Connection c = f.newConnection(); Channel ch = c.createChannel()) {
            return ch.messageCount(queue);
        }
    }
}
