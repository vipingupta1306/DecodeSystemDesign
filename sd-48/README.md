# sd-48: code for Decode System Design #48

How Does Kafka Never Lose a Message When a Broker Dies? (Offsets & ISR Explained)

All code for this video is in this folder (Java 17, Spring Boot 3, Spring Kafka, tested 2026-12-16).

| File | What it is |
|---|---|
| `springboot/` | Run `cd springboot && mvn spring-boot:run` (starts a real 3-broker Kafka cluster in-process, then shuts brokers down one by one) |
| `springboot/src/main/java/com/decode/orderlog/problem/RiskyProducer.java` | PROBLEM: acks=1, used with a topic that has 1 copy |
| `springboot/src/main/java/com/decode/orderlog/KafkaTopics.java` | SOLUTION: `orders` with 3 copies, min.insync.replicas=2, unclean leader election off (and the risky 1-copy topic) |
| `springboot/src/main/resources/application.properties` | SOLUTION: acks=all, idempotence, auto commit off; broker settings in comments |
| `springboot/src/main/java/com/decode/orderlog/OrderLogApplication.java` | the demo: write, warehouse commits offset 3, broker 1 dies, warehouse resumes, broker 2 dies, write refused |
| `output.txt` | what the demo prints |

Production: set `spring.kafka.bootstrap-servers` to your brokers and remove `EmbeddedKafkaKraftBroker`; use `.replicas(3)` instead of `assignReplicas` (the demo pins broker 1 as leader so it knows which broker to stop). In each broker's `server.properties`: `default.replication.factor=3`, `min.insync.replicas=2`, `unclean.leader.election.enable=false`, `broker.rack=<zone>`. Alert on under-replicated partitions and consumer lag.

## Output

```
WRITE    order-6001 saved at offset 0 (acks=all: leader + in-sync copies have it)
WRITE    order-6002 saved at offset 1 (acks=all: leader + in-sync copies have it)
WRITE    order-6003 saved at offset 2 (acks=all: leader + in-sync copies have it)
WRITE    order-6004 saved at offset 3 (acks=all: leader + in-sync copies have it)
WRITE    order-6005 saved at offset 4 (acks=all: leader + in-sync copies have it)
PROBLEM  orders-risky: copies on [1], in-sync (ISR) [1], leader broker 1, high watermark 5
SOLUTION orders: copies on [1, 2, 0], in-sync (ISR) [1, 2, 0], leader broker 1, high watermark 5
   [warehouse] offset 0 order-6001 packed
   [warehouse] offset 1 order-6002 packed
   [warehouse] offset 2 order-6003 packed
   [warehouse] committed offset 3 (next order to read), then the warehouse service restarts
CRASH    *** broker 1 dies (it was the leader of both topics) ***
PROBLEM  orders-risky: copies on [1], in-sync (ISR) [1], leader NONE (offline), high watermark -
PROBLEM  orders-risky: 0 of 5 orders readable. With broker 1's disk gone, they are LOST
SOLUTION orders: copies on [1, 2, 0], in-sync (ISR) [2, 0], leader broker 2, high watermark 5
   [warehouse] offset 3 order-6004 packed (continued after the broker died)
   [warehouse] offset 4 order-6005 packed (continued after the broker died)
SOLUTION warehouse read 2 remaining orders, none lost, none repeated
CRASH    *** broker 2 also dies: only 1 in-sync copy left ***
SOLUTION orders: copies on [1, 2, 0], in-sync (ISR) [0], leader broker 0, high watermark 5
SOLUTION order-6006 REFUSED: in-sync copies 1, below min.insync.replicas=2. Kafka will not say "saved" (producer gave up after retries: TimeoutException)
```
