package com.decode.orderemail;

import com.rabbitmq.client.Channel;
import org.springframework.amqp.rabbit.connection.ChannelProxy;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicBoolean;

/** SOLUTION: the email worker sends the email FIRST and acks AFTER. No ack, no delete. */
@Component
public class EmailWorker {

    private final EmailProvider email;
    private final AtomicBoolean crashOnce = new AtomicBoolean(false);
    private volatile String crashOn = "";

    public EmailWorker(EmailProvider email) { this.email = email; }

    @RabbitListener(id = "email-worker", queues = RabbitConfig.ORDER_EMAILS, autoStartup = "false")
    public void onOrderPlaced(String orderId, Channel channel,
                              @Header(AmqpHeaders.DELIVERY_TAG) long tag,
                              @Header(AmqpHeaders.REDELIVERED) boolean redelivered) throws Exception {
        String worker = Thread.currentThread().getName().replace("email-worker-", "worker-");
        if (orderId.equals(crashOn) && crashOnce.compareAndSet(true, false)) {
            System.out.printf("   [%s] took %s ... *** CRASH before the ack ***%n", worker, orderId);
            ((ChannelProxy) channel).getTargetChannel().close();   // demo: like the worker dying, its channel to the broker is gone
            return;
        }
        email.send(orderId);
        channel.basicAck(tag, false);  // "done": only now the broker deletes the message
        System.out.printf("   [%s] %s email sent, ack%s%n", worker, orderId, redelivered ? " (redelivered by the broker)" : "");
    }

    /** demo switch: crash once on this order */
    public void crashOnceOn(String orderId) {
        this.crashOn = orderId;
        this.crashOnce.set(true);
    }
}
