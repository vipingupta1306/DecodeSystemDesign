# sd-46: code for Decode System Design #46

Why Should Order Emails Never Block Checkout? (Message Queues & Acks Explained)

All code for this video is in this folder (Java 17, Spring Boot 3, Spring AMQP, tested 2026-12-16).

| File | What it is |
|---|---|
| `springboot/` | Checkout + email workers. Run `cd springboot && mvn spring-boot:run` (starts an AMQP 0-9-1 broker, the protocol RabbitMQ speaks, in-process for the demo) |
| `springboot/src/main/java/com/decode/orderemail/problem/SyncCheckout.java` | PROBLEM 1: checkout calls the slow email provider and waits |
| `springboot/src/main/java/com/decode/orderemail/problem/AutoAckWorker.java` | PROBLEM 2: autoAck worker, a crash loses the email |
| `springboot/src/main/resources/application.properties` | SOLUTION: publisher confirms, manual ack, prefetch, number of workers |
| `springboot/src/main/java/com/decode/orderemail/RabbitConfig.java` | SOLUTION: durable queue `order-emails` |
| `springboot/src/main/java/com/decode/orderemail/CheckoutService.java` | SOLUTION: publish the order id, wait for the broker's confirm, return |
| `springboot/src/main/java/com/decode/orderemail/EmailWorker.java` | SOLUTION: send the email, then `basicAck`; demo crash before the ack, the broker redelivers |
| `springboot/src/main/java/com/decode/orderemail/EmailProvider.java` | stand-in for the email provider (2 s per email) |
| `springboot/src/main/java/com/decode/orderemail/DemoBroker.java` | demo only: in-process broker (Apache Qpid Broker-J) |
| `springboot/src/main/java/com/decode/orderemail/OrderEmailApplication.java` | the demo |
| `output.txt` | what the demo prints |

Production: run RabbitMQ (for example `docker run -p 5672:5672 rabbitmq:4`, or a managed RabbitMQ), delete `DemoBroker` and the three `qpid-broker-*` dependencies, and set `spring.rabbitmq.host`. Keep RabbitMQ's `consumer_timeout` (default 30 minutes) longer than your slowest job; on AWS SQS set the queue's visibility timeout the same way. Send the order id to the email provider as an idempotency key, because a redelivered message can be sent twice. For failing messages add a retry with backoff and a dead letter queue (`x-dead-letter-exchange`).

## Output

```
PROBLEM  checkout calls the slow email provider directly:
   order-3001 checkout took 2,000 ms (customer waited for the email)
   order-3002 checkout took 2,000 ms (customer waited for the email)
   order-3003 checkout took 2,000 ms (customer waited for the email)
PROBLEM  3 customers waited 6,000 ms in total, only for emails
PROBLEM  autoAck worker took order-3002 and crashed before sending. Messages left in queue: 0 -> email LOST
SOLUTION checkout only puts a message in the queue (publisher confirm), then returns:
   order-3001 checkout took 3 ms
   order-3002 checkout took 1 ms
   order-3003 checkout took 1 ms
   order-3004 checkout took 1 ms
   order-3005 checkout took 4 ms
SOLUTION 2 email workers start (manual ack after the email is sent):
   [worker-2] order-3002 email sent, ack
   [worker-1] order-3001 email sent, ack
   [worker-1] took order-3003 ... *** CRASH before the ack ***
   [worker-2] order-3004 email sent, ack
   [worker-3] order-3003 email sent, ack (redelivered by the broker)
   [worker-2] order-3005 email sent, ack
SOLUTION emails sent: 5 of 5, each once: true
```
