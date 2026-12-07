/*
 * Video 42: Two-Phase Commit (Decode System Design)
 * PROBLEM:  money debited in one database, app crashed, never credited in the other.
 * SOLUTION: XA data sources + a transaction manager (Atomikos): one @Transactional method, prepare then commit.
 * Run: mvn spring-boot:run
 */
package com.decode.transfer;

import com.decode.transfer.problem.TwoLocalTransactions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootApplication
public class TransferApplication implements CommandLineRunner {

    private final TransferService service;
    private final JdbcTemplate accounts, merchants;

    public TransferApplication(TransferService service, @Qualifier("accountsDb") JdbcTemplate accounts,
                               @Qualifier("merchantsDb") JdbcTemplate merchants) {
        this.service = service; this.accounts = accounts; this.merchants = merchants;
    }

    public static void main(String[] args) { System.exit(SpringApplication.exit(SpringApplication.run(TransferApplication.class, args))); }

    private void reset() {
        accounts.update("UPDATE account SET balance = 10000 WHERE name = 'Rahul'");
        merchants.update("UPDATE merchant SET balance = 0 WHERE name = 'ShopKart'");
    }

    private String balances() { return "Rahul " + service.rahul() + ", ShopKart " + service.shopkart() + " (total " + (service.rahul() + service.shopkart()) + ")"; }

    @Override
    public void run(String... args) throws Exception {
        accounts.execute("CREATE TABLE IF NOT EXISTS account(name VARCHAR(20) PRIMARY KEY, balance INT)");
        merchants.execute("CREATE TABLE IF NOT EXISTS merchant(name VARCHAR(20) PRIMARY KEY, balance INT)");
        accounts.update("MERGE INTO account KEY(name) VALUES('Rahul', 10000)");
        merchants.update("MERGE INTO merchant KEY(name) VALUES('ShopKart', 0)");

        System.out.println("START    " + balances());
        try { TwoLocalTransactions.transfer(accounts, merchants, 5000, true); } catch (Exception e) { System.out.println("PROBLEM  two local transactions, crash in the middle: " + e.getMessage()); }
        System.out.println("PROBLEM  " + balances() + "  -> 5000 vanished");

        reset();
        try { service.transfer(5000, true); } catch (Exception e) { System.out.println("SOLUTION 2PC, same crash: " + e.getMessage() + " -> both rolled back"); }
        System.out.println("SOLUTION " + balances() + "  -> nothing lost");
        service.transfer(5000, false);
        System.out.println("SOLUTION 2PC, no crash: prepare on both, commit on both -> " + balances());

        BlockingDemo.run();
    }
}
