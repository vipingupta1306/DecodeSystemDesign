package com.decode.transfer.problem;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * PROBLEM: two databases, two separate local transactions.
 * Each commit is final. A crash between them leaves money debited and never credited.
 */
public class TwoLocalTransactions {

    public static void transfer(JdbcTemplate accounts, JdbcTemplate merchants, int amount, boolean crashBetweenSteps) {
        accounts.update("UPDATE account SET balance = balance - ? WHERE name = 'Rahul'", amount);   // commit #1: final
        if (crashBetweenSteps) throw new IllegalStateException("app crashed between debit and credit");
        merchants.update("UPDATE merchant SET balance = balance + ? WHERE name = 'ShopKart'", amount); // commit #2: never runs
    }
}
