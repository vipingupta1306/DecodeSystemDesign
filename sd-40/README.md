# sd-40: code for Decode System Design #40

Why Do Two Workers Both Think They Own the Job? (Distributed Locks & Fencing Explained)

All code for this video is in this folder (Java 17, Spring Boot 3, tested 2026-11-30).

| File | What it is |
|---|---|
| `springboot/` | Nightly settlement job: Redisson + a real redis-server process for the demo. Run `cd springboot && mvn spring-boot:run` |
| `springboot/src/main/java/com/decode/settlement/problem/PlainRedisLock.java` | PROBLEM: SET key worker NX PX 2000, expires while the worker is frozen |
| `springboot/src/main/java/com/decode/settlement/SettlementJob.java` | SOLUTION: Redisson lock with explicit lease + fencing token from an atomic counter |
| `springboot/src/main/java/com/decode/settlement/SettlementStore.java` | SOLUTION: rejects any write with a token lower than the highest seen |
| `springboot/src/main/java/com/decode/settlement/SettlementApplication.java` | the demo: worker A freezes past its lock lifetime, worker B takes over, A wakes up |
| `config/redisson-production.yaml` | production Redisson config (Sentinel, retries, watchdog), not used by the demo |
| `output.txt` | what the demo prints |

Production: remove `embedded-redis` from pom.xml and the `RedisServer` lines in `SettlementApplication`, and create the client from `redisson-production.yaml` (Sentinel or Cluster). Use 30 s as lease time (the demo uses 2 s so you do not wait). In a real database the store check is one line: `UPDATE settlement SET ..., token = :t WHERE token < :t`.

## Output

```
PROBLEM  worker-A: got the lock = true
PROBLEM  worker-B: got the lock = true (A's lock expired)
PROBLEM  worker-A wakes up, still thinks it holds the lock, writes
PROBLEM  settlement written 2 times -> merchants paid twice: [worker-B: settlement for 1,200 merchants, worker-A: settlement for 1,200 merchants]
SOLUTION worker-A: got the lock, fencing token 1
SOLUTION worker-A: paused for 3500 ms (GC pause)
SOLUTION worker-B: got the lock, fencing token 2
SOLUTION worker-B: write accepted
SOLUTION store: REJECTED worker-A with token 1 (already saw token 2)
SOLUTION worker-A: write rejected, I am an old lock holder, stop
SOLUTION settlement written 1 time: [worker-B token 2: settlement for 1,200 merchants]
```
