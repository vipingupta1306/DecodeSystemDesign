package com.decode.transfer;

import org.h2.jdbcx.JdbcDataSource;

import javax.sql.XAConnection;
import javax.transaction.xa.XAResource;
import javax.transaction.xa.Xid;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;

/**
 * What "coordinator crashed after prepare" looks like: the database has promised to commit, so it keeps the row
 * locked until someone gives the final decision. Driven by hand with the plain XA interface.
 */
public class BlockingDemo {

    record SimpleXid(byte[] gtrid) implements Xid {
        public int getFormatId() { return 1; }
        public byte[] getGlobalTransactionId() { return gtrid; }
        public byte[] getBranchQualifier() { return new byte[] {1}; }
    }

    public static void run() throws Exception {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:blocking;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1500");
        ds.setUser("sa");
        try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE account(name VARCHAR(20) PRIMARY KEY, balance INT)");
            s.execute("INSERT INTO account VALUES('Rahul', 10000)");
        }
        XAConnection xa = ds.getXAConnection();
        XAResource res = xa.getXAResource();
        Xid xid = new SimpleXid("transfer-9001".getBytes());
        res.start(xid, XAResource.TMNOFLAGS);
        try (Statement s = xa.getConnection().createStatement()) { s.execute("UPDATE account SET balance = balance - 5000 WHERE name = 'Rahul'"); }
        res.end(xid, XAResource.TMSUCCESS);
        res.prepare(xid);                                   // phase 1: "yes, I can commit". Now the coordinator "crashes".
        System.out.println("PROBLEM  coordinator crashed after prepare: Rahul's row is locked, waiting for a decision");

        try (Connection other = ds.getConnection(); Statement s = other.createStatement()) {
            long t = System.currentTimeMillis();
            s.execute("UPDATE account SET balance = balance + 1 WHERE name = 'Rahul'");
            System.out.println("PROBLEM  unexpected: update went through");
        } catch (SQLException e) {
            System.out.println("PROBLEM  another request on the same row: BLOCKED (lock timeout) -> every payment for Rahul waits");
        }

        Xid[] inDoubt = res.recover(XAResource.TMSTARTRSCAN | XAResource.TMENDRSCAN);   // what the restarted coordinator does first
        System.out.println("SOLUTION recovery finds " + inDoubt.length + " in-doubt transaction(s): " + new String(inDoubt[0].getGlobalTransactionId()));
        res.commit(inDoubt[0], false);                      // the decision log said COMMIT
        try (Connection other = ds.getConnection(); Statement s = other.createStatement()) {
            s.execute("UPDATE account SET balance = balance + 1 WHERE name = 'Rahul'");
            var rs = s.executeQuery("SELECT balance FROM account WHERE name = 'Rahul'"); rs.next();
            System.out.println("SOLUTION decision applied, lock released, balance now " + rs.getInt(1));
        }
        xa.close();
    }
}
