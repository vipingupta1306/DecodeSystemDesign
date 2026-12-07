# sd-42: code for Decode System Design #42

What Happens When Money Leaves the Bank but Never Arrives? (Two-Phase Commit Explained)

All code for this video is in this folder (Java 17, Spring Boot 3, tested 2026-11-30).

| File | What it is |
|---|---|
| `springboot/` | Transfer service: Spring + Atomikos with two XA data sources (two H2 databases). Run `cd springboot && mvn spring-boot:run` |
| `springboot/src/main/java/com/decode/transfer/problem/TwoLocalTransactions.java` | PROBLEM: two separate commits, crash in the gap |
| `springboot/src/main/java/com/decode/transfer/XaConfig.java` | SOLUTION: XA data sources + one transaction manager (timeout, coordinator log directory) |
| `springboot/src/main/java/com/decode/transfer/TransferService.java` | SOLUTION: one @Transactional method over both databases |
| `springboot/src/main/java/com/decode/transfer/BlockingDemo.java` | what blocking looks like: prepare by hand, coordinator "crashes", row stays locked, recovery commits it |
| `springboot/src/main/java/com/decode/transfer/TransferApplication.java` | the demo |
| `output.txt` | what the demo prints |

Production: replace the two H2 data sources with your databases' XA data sources (PostgreSQL: set `max_prepared_transactions` above 0; MySQL: XA is on). Put `com.atomikos.icatch.log_base_dir` on a persistent, backed-up disk. Atomikos prints a registration notice at start-up; it is harmless. Do not use 2PC for calls to outside HTTP APIs.

## Output

```
START    Rahul 10000, ShopKart 0 (total 10000)
PROBLEM  two local transactions, crash in the middle: app crashed between debit and credit
PROBLEM  Rahul 5000, ShopKart 0 (total 5000)  -> 5000 vanished
SOLUTION 2PC, same crash: app crashed between debit and credit -> both rolled back
SOLUTION Rahul 10000, ShopKart 0 (total 10000)  -> nothing lost
SOLUTION 2PC, no crash: prepare on both, commit on both -> Rahul 5000, ShopKart 5000 (total 10000)
PROBLEM  coordinator crashed after prepare: Rahul's row is locked, waiting for a decision
PROBLEM  another request on the same row: BLOCKED (lock timeout) -> every payment for Rahul waits
SOLUTION recovery finds 1 in-doubt transaction(s): transfer-9001
SOLUTION decision applied, lock released, balance now 5001
```
