# sd-43: code for Decode System Design #43

What Happens When 2PC Blocks Forever? (Saga Pattern Explained)

All code for this video is in this folder (Java 17, Spring Boot 3, Temporal SDK 1.32.1, tested 2026-12-01).

| File | What it is |
|---|---|
| `springboot/` | Order service: a Temporal saga over Inventory, Payment and Delivery. Run `cd springboot && mvn spring-boot:run` (starts an in-memory Temporal server for the demo) |
| `springboot/src/main/java/com/decode/ordersaga/problem/NoCompensation.java` | PROBLEM: three calls one after another, no undo |
| `springboot/src/main/java/com/decode/ordersaga/OrderActivities.java` | SOLUTION: every step and its compensation |
| `springboot/src/main/java/com/decode/ordersaga/OrderWorkflowImpl.java` | SOLUTION: the saga (step, addCompensation, compensate on failure; timeout + retry policy) |
| `springboot/src/main/java/com/decode/ordersaga/ShopKartServices.java` | demo stand-in for the three services |
| `springboot/src/main/java/com/decode/ordersaga/OrderSagaApplication.java` | the demo (workflow id = order id, duplicate start rejected) |
| `springboot/src/main/resources/application.properties` | Temporal target, task queue, step timeout, attempts, backoff |
| `output.txt` | what the demo prints |

Production: point the client at your Temporal cluster (or Temporal Cloud) instead of `TestWorkflowEnvironment`; the cluster's database (Postgres, MySQL or Cassandra) keeps the saga state, so back it up. Make refunds safe to repeat (pass the order id as the refund's idempotency key).

## Output

```
PROBLEM  order-1001, courier service down:
   [no saga] reserveStock  phone held for order-1001
   [no saga] chargePayment Rahul charged 20000
   [no saga] bookCourier   courier service DOWN
PROBLEM  result: FAILED (courier service down) and nothing undone -> Rahul charged 20000, phone RESERVED, no delivery, no refund
SOLUTION order-1002, same failure, Temporal saga:
   [worker] reserveStock  phone held for order-1002
   [worker] chargePayment Rahul charged 20000
   [worker] bookCourier   courier service DOWN
   [worker] bookCourier   courier service DOWN
   [worker] bookCourier   courier service DOWN
   [worker] refundPayment UNDO: 20000 refunded to Rahul
   [worker] releaseStock  UNDO: phone back on sale
SOLUTION result: CANCELLED and money refunded -> Rahul charged 0 (net), phone RELEASED
SOLUTION order-1003, courier glitch (fails twice, then works):
   [worker] reserveStock  phone held for order-1003
   [worker] chargePayment Rahul charged 20000
   [worker] bookCourier   timeout, will retry
   [worker] bookCourier   timeout, will retry
   [worker] bookCourier   courier booked
SOLUTION result: CONFIRMED (retry policy, no undo needed)
SOLUTION order-1004, checkout app crashes after the payment step:
   [worker] reserveStock  phone held for order-1004
   [worker] chargePayment Rahul charged 20000
   [worker] bookCourier   timeout, will retry
   [checkout-app] *** CRASH: the app that started order-1004 is gone ***
   [worker] bookCourier   courier booked
SOLUTION restarted app asks Temporal for order-1004: CONFIRMED (the saga went on without the app)
SOLUTION starting order-1004 again: refused, workflow id = order id (no second charge)
SOLUTION saga state of order-1004 in Temporal: 3 steps completed, payment charged 20000 once
```
