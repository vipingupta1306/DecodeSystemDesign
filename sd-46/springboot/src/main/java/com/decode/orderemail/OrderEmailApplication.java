/*
 * Video 46: Message Queues & Acks (Decode System Design)
 * PROBLEM 1: checkout waits for a slow email provider.
 * PROBLEM 2: a queue with autoAck: a worker crash loses the email.
 * SOLUTION:  RabbitMQ + Spring AMQP: checkout publishes (publisher confirm) and returns,
 *            workers ack only after the email is sent, the broker redelivers unacked messages.
 * Run: mvn spring-boot:run   (starts an AMQP 0-9-1 broker in-process for the demo)
 */
package com.decode.orderemail;

import com.decode.orderemail.problem.AutoAckWorker;
import com.decode.orderemail.problem.SyncCheckout;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.List;

@SpringBootApplication
public class OrderEmailApplication implements CommandLineRunner {

    private static final int PORT = 5672;

    private final EmailProvider email;
    private final CheckoutService checkout;
    private final EmailWorker worker;
    private final RabbitListenerEndpointRegistry listeners;
    private final RabbitTemplate rabbit;
    private final AmqpAdmin admin;

    public OrderEmailApplication(EmailProvider email, CheckoutService checkout, EmailWorker worker,
                                 RabbitListenerEndpointRegistry listeners, RabbitTemplate rabbit, AmqpAdmin admin) {
        this.email = email;
        this.checkout = checkout;
        this.worker = worker;
        this.listeners = listeners;
        this.rabbit = rabbit;
        this.admin = admin;
    }

    public static void main(String[] args) throws Exception {
        DemoBroker broker = new DemoBroker();   // demo only
        broker.start(PORT);
        int code = 1;
        try {
            code = SpringApplication.exit(SpringApplication.run(OrderEmailApplication.class, args));
        } finally {
            broker.stop();
            System.exit(code);
        }
    }

    @Override
    public void run(String... args) throws Exception {
        List<String> orders = List.of("order-3001", "order-3002", "order-3003", "order-3004", "order-3005");
        admin.initialize();

        // PROBLEM 1: checkout waits for the email provider (2 s per email on sale day)
        System.out.println("PROBLEM  checkout calls the slow email provider directly:");
        SyncCheckout sync = new SyncCheckout(email);
        long total = 0;
        for (String id : orders.subList(0, 3)) {
            long ms = sync.placeOrder(id);
            total += ms;
            System.out.printf("   %s checkout took %,d ms (customer waited for the email)%n", id, ms);
        }
        System.out.printf("PROBLEM  3 customers waited %,d ms in total, only for emails%n", total);

        // PROBLEM 2: a queue, but autoAck = true
        rabbit.convertAndSend("", "order-emails-autoack-demo", "order-3002");
        String taken = AutoAckWorker.takeAndCrash("localhost", PORT, "order-emails-autoack-demo");
        long left = AutoAckWorker.messagesLeft("localhost", PORT, "order-emails-autoack-demo");
        System.out.printf("PROBLEM  autoAck worker took %s and crashed before sending. Messages left in queue: %d -> email LOST%n", taken, left);

        // SOLUTION: publish and return; workers ack after the work
        email.reset();
        worker.crashOnceOn("order-3003");
        System.out.println("SOLUTION checkout only puts a message in the queue (publisher confirm), then returns:");
        for (String id : orders) {
            System.out.printf("   %s checkout took %,d ms%n", id, checkout.placeOrder(id));
        }
        System.out.println("SOLUTION 2 email workers start (manual ack after the email is sent):");
        listeners.getListenerContainer("email-worker").start();
        for (int i = 0; i < 200 && email.sent().size() < orders.size(); i++) Thread.sleep(100);
        Thread.sleep(500);
        listeners.getListenerContainer("email-worker").stop();
        System.out.printf("SOLUTION emails sent: %d of %d, each once: %s%n", email.sent().size(), orders.size(),
                email.sent().stream().distinct().count() == orders.size());
    }
}
