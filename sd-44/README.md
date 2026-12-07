# sd-44: code for Decode System Design #44

Why Were You Charged Once When You Clicked Pay Twice? (Idempotency Explained)

All code for this video is in this folder (Java 17, Spring Boot 3, tested 2026-12-01).

| File | What it is |
|---|---|
| `springboot/` | Payment API with an Idempotency-Key header. Run `cd springboot && mvn spring-boot:run` (the demo calls its own API, then exits) |
| `springboot/src/main/java/com/decode/payments/problem/NaivePaymentController.java` | PROBLEM: charges on every request |
| `springboot/src/main/resources/schema.sql` | SOLUTION: the key table (key primary key, request hash, status, saved reply, created at) |
| `springboot/src/main/java/com/decode/payments/IdempotencyStore.java` | SOLUTION: insert-first with the unique key, saved reply, 24 h cleanup job |
| `springboot/src/main/java/com/decode/payments/PaymentController.java` | SOLUTION: replay saved reply, 409 in progress, 422 different request, key passed on to the gateway |
| `springboot/src/main/java/com/decode/payments/PaymentGateway.java` | demo stand-in for the outside gateway (which also accepts a key, like Stripe) |
| `springboot/src/main/java/com/decode/payments/PaymentsApplication.java` | the demo: double tap, lost response + retry, same key with a new amount |
| `output.txt` | what the demo prints |

Production: replace H2 with PostgreSQL (`INSERT ... ON CONFLICT (idem_key) DO NOTHING` and check the row count). The app makes one UUID when the checkout screen opens and reuses it on every retry.

## Output

```
PROBLEM  Pay tapped twice:       gateway charges = 2, Rahul paid 40000
PROBLEM  response lost (timeout), app retries ...
PROBLEM  lost response + retry:  gateway charges = 2, Rahul paid 40000
SOLUTION Pay tapped twice:       answers = 201 | 409 {"error":"same payment is in progress, retry in a moment"}
SOLUTION                         gateway charges = 1, Rahul paid 20000
SOLUTION response lost (timeout), app retries with the same key ...
SOLUTION retry answer:           201 {"paymentId":"pay_1","status":"PAID"} (Idempotent-Replayed: true)
SOLUTION lost response + retry:  gateway charges = 1, Rahul paid 20000
SOLUTION same key, new amount:   422 {"error":"key reused with a different request"}
```
