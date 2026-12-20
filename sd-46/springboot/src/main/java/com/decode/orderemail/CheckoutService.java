package com.decode.orderemail;

import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/** SOLUTION: checkout only drops an "order placed" message in the queue and returns. */
@Service
public class CheckoutService {

    private final RabbitTemplate rabbit;

    public CheckoutService(RabbitTemplate rabbit) { this.rabbit = rabbit; }

    public long placeOrder(String orderId) throws Exception {
        long start = System.currentTimeMillis();
        // ... payment done, stock reserved ...
        CorrelationData confirm = new CorrelationData(orderId);
        rabbit.convertAndSend("", RabbitConfig.ORDER_EMAILS, orderId, confirm);
        // publisher confirm: the broker has safely stored the message
        if (!confirm.getFuture().get(5, TimeUnit.SECONDS).isAck()) {
            throw new IllegalStateException("broker did not store " + orderId);
        }
        return System.currentTimeMillis() - start;  // customer is done here
    }
}
