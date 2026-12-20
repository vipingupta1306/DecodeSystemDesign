# sd-47: code for Decode System Design #47

How Do 5 Services Get the Same Event? (Pub/Sub & Fan-Out Explained)

All code for this video is in this folder (Java 17, Spring Boot 3, Spring Kafka, tested 2026-12-16).

| File | What it is |
|---|---|
| `springboot/` | Checkout publishing "order placed" + five subscriber services. Run `cd springboot && mvn spring-boot:run` (starts a real Kafka broker in-process for the demo) |
| `springboot/src/main/java/com/decode/orderevents/problem/SharedGroupServices.java` | PROBLEM: five services with the same group id, each order reaches only one |
| `springboot/src/main/java/com/decode/orderevents/KafkaTopics.java` | SOLUTION: topic `order-placed`, partitions, retention 7 days |
| `springboot/src/main/java/com/decode/orderevents/OrderSubscribers.java` | SOLUTION: one group id per service, plus a recommendation service added later |
| `springboot/src/main/resources/application.properties` | SOLUTION: auto-offset-reset=earliest, max-poll-records, acks=all |
| `springboot/src/main/java/com/decode/orderevents/OrderEventsApplication.java` | the demo |
| `springboot/src/main/java/com/decode/orderevents/Inbox.java` | demo only: counts what each service received |
| `output.txt` | what the demo prints |

In the PROBLEM part Kafka splits the 5 partitions between the 5 members of the shared group, so which service gets how many orders changes from run to run; the total is always 10 instead of 50.

Production: set `spring.kafka.bootstrap-servers` to your brokers and remove `EmbeddedKafkaKraftBroker`; use `replicas(3)`; each service is its own application with its own `spring.kafka.consumer.group-id`. On AWS without Kafka: an SNS topic with one SQS queue per service. With RabbitMQ: a fanout exchange with one queue per service.

## Output

```
PROBLEM  10 orders published, 5 services in ONE group (like one queue):
   email      received  4 of 10
   loyalty    received  0 of 10
   warehouse  received  2 of 10
   analytics  received  1 of 10
   fraud      received  3 of 10
PROBLEM  each order reached only 1 service: 10 deliveries instead of 50
SOLUTION 10 orders published ONCE to topic order-placed, each service has its own group id:
   email      received 10 of 10
   loyalty    received 10 of 10
   warehouse  received 10 of 10
   analytics  received 10 of 10
   fraud      received 10 of 10
SOLUTION 50 deliveries: every service got every order
SOLUTION new recommendation service subscribed later, no change in the order service: received 10 of 10 old orders (auto-offset-reset=earliest)
```
