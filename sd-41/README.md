# sd-41: code for Decode System Design #41

Why Not Build Locks Yourself in Every Service? (ZooKeeper & etcd Explained)

All code for this video is in this folder (Java 17, Spring Boot 3, tested 2026-11-30).

| File | What it is |
|---|---|
| `springboot/` | Lock client: Apache Curator + a real 3-server ZooKeeper ensemble for the demo. Run `cd springboot && mvn spring-boot:run` |
| `springboot/src/main/java/com/decode/coord/problem/DbRowLock.java` | PROBLEM: lock as a database row, never released if the holder dies, waiters keep polling |
| `springboot/src/main/java/com/decode/coord/CoordinationClient.java` | SOLUTION: Curator client + InterProcessMutex, session/connection timeouts, retry policy, connection state listener, token = sequence number |
| `springboot/src/main/java/com/decode/coord/CoordinationApplication.java` | the demo: stuck database lock, then three services, a crash, and the hand-over |
| `springboot/src/main/resources/application.properties` | ZooKeeper connect string (production), session timeout 10 s, connection timeout 3 s, lock path |
| `output.txt` | what the demo prints (millisecond numbers change from run to run) |

Production: remove `curator-test` from pom.xml and the `TestingCluster` lines, set `zookeeper.connect` to your 3 (or 5) servers in different zones. etcd users: the same three ideas are a lease with keep-alive (ephemeral), the key revision (sequence number, usable as a fencing token) and a watch.

## Output

```
PROBLEM  team A takes the database-row lock, then its service crashes (never unlocks)
PROBLEM  3 waiters asked the database 61 times in 2 seconds and the lock is still stuck
PROBLEM  with 40 services polling every 100 ms: 400 queries per second just to ask 'is it free yet?'
SOLUTION ZooKeeper ensemble: 3 servers, majority 2
SOLUTION service-A holds the lock, fencing token 0
SOLUTION waiting line (each node is ephemeral, each waiter watches only the node before it): [lock-0000000000, lock-0000000001, lock-0000000002]
SOLUTION service-A crashes without unlocking (session ends)
SOLUTION service-B holds the lock, fencing token 1 (higher than the previous holder)
SOLUTION service-B got the lock 320 ms after the crash, nobody polled
SOLUTION service-C holds the lock, fencing token 2 (higher than the previous holder)
```
