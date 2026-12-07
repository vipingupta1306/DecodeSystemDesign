package com.decode.transfer;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferService {

    private final JdbcTemplate accounts;
    private final JdbcTemplate merchants;

    public TransferService(@Qualifier("accountsDb") JdbcTemplate accounts, @Qualifier("merchantsDb") JdbcTemplate merchants) {
        this.accounts = accounts;
        this.merchants = merchants;
    }

    /**
     * SOLUTION: ONE @Transactional method, two databases. Spring asks the coordinator to run
     * prepare on both, then commit on both. Any exception means rollback on both.
     */
    @Transactional(rollbackFor = Exception.class)
    public void transfer(int amount, boolean crashBetweenSteps) {
        accounts.update("UPDATE account SET balance = balance - ? WHERE name = 'Rahul'", amount);
        if (crashBetweenSteps) throw new IllegalStateException("app crashed between debit and credit");
        merchants.update("UPDATE merchant SET balance = balance + ? WHERE name = 'ShopKart'", amount);
    }

    public int rahul()    { return accounts.queryForObject("SELECT balance FROM account WHERE name = 'Rahul'", Integer.class); }
    public int shopkart() { return merchants.queryForObject("SELECT balance FROM merchant WHERE name = 'ShopKart'", Integer.class); }
}
