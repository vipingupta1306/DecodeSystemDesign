# sd-45: code for Decode System Design #45

Can a System Really Deliver a Message Exactly Once? (Delivery Guarantees Explained)

All code for this video is in this folder (Java 17, Spring Boot 3, Spring Kafka, tested 2026-12-01).

| File | What it is |
|---|---|
| `springboot/` | Loyalty service reading "order placed" events. Run `cd springboot && mvn spring-boot:run` (starts a real Kafka broker in-process for the demo) |
| `springboot/src/main/java/com/decode/loyalty/problem/HandMadeConsumer.java` | PROBLEM: commit first (loses an order) and commit after (counts it twice) |
| `springboot/src/main/resources/application.properties` | SOLUTION: acks=all, idempotence, auto commit off, ack-mode record, read_committed |
| `springboot/src/main/resources/schema.sql` | SOLUTION: `processed_event` table (event id primary key) |
| `springboot/src/main/java/com/decode/loyalty/LoyaltyService.java` | SOLUTION: idempotent consumer, event id and points in one transaction |
| `springboot/src/main/java/com/decode/loyalty/OrderPlacedListener.java` | SOLUTION: `@KafkaListener`, crash after the work and before the ack (demo) |
| `springboot/src/main/java/com/decode/loyalty/KafkaConfig.java` | error handler: 3 retries, 1 s apart (add a DeadLetterPublishingRecoverer in production) |
| `springboot/src/main/java/com/decode/loyalty/LoyaltyApplication.java` | the demo |
| `output.txt` | what the demo prints |

Production: set `spring.kafka.bootstrap-servers` to your brokers and remove `EmbeddedKafkaKraftBroker`; use PostgreSQL for the Loyalty database; keep `processed_event` rows longer than the topic's retention. Kafka-to-Kafka only: Kafka Streams `processing.guarantee=exactly_once_v2`.

## Output

```
PRODUCER 5 order-placed events sent for Rahul (idempotent producer, acks=all). Correct total: 500 points
PROBLEM  at-most-once (commit first, then work), crash on order-2003:
   [loyalty-at-most-once] order-2001 +100 points
   [loyalty-at-most-once] order-2002 +100 points
   [loyalty-at-most-once] *** CRASH while handling order-2003 (offset already committed) ***
   [loyalty-at-most-once] order-2004 +100 points
   [loyalty-at-most-once] order-2005 +100 points
PROBLEM  Rahul got 400 points -> order-2003 LOST
PROBLEM  at-least-once (work first, then commit), crash on order-2003:
   [loyalty-at-least-once] order-2001 +100 points
   [loyalty-at-least-once] order-2002 +100 points
   [loyalty-at-least-once] order-2003 +100 points
   [loyalty-at-least-once] *** CRASH while handling order-2003 (points given, offset not committed) ***
   [loyalty-at-least-once] order-2003 +100 points
   [loyalty-at-least-once] order-2004 +100 points
   [loyalty-at-least-once] order-2005 +100 points
PROBLEM  Rahul got 600 points -> order-2003 counted TWICE
SOLUTION at-least-once + idempotent consumer, same crash on order-2003:
   [loyalty-service] order-2001 +100 points
   [loyalty-service] order-2002 +100 points
   [loyalty-service] order-2003 +100 points
   [loyalty-service] *** CRASH after the work, before the ack: Kafka will deliver order-2003 again ***
   [loyalty-service] order-2003 already handled, skipped (duplicate)
   [loyalty-service] order-2004 +100 points
   [loyalty-service] order-2005 +100 points
SOLUTION Rahul got 500 points -> every order counted exactly once
```
