package com.decode.transfer;

import com.atomikos.icatch.jta.UserTransactionImp;
import com.atomikos.icatch.jta.UserTransactionManager;
import com.atomikos.jdbc.AtomikosDataSourceBean;
import org.h2.jdbcx.JdbcDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.jta.JtaTransactionManager;

import java.util.Properties;

/** SOLUTION: both databases are XA data sources, and ONE coordinator runs two-phase commit across them. */
@Configuration
@EnableTransactionManagement
public class XaConfig {

    @Bean(initMethod = "init", destroyMethod = "close")
    UserTransactionManager atomikosTransactionManager(@Value("${transfer.tx-timeout-seconds}") int timeout,
                                                      @Value("${transfer.log-dir}") String logDir) throws Exception {
        System.setProperty("com.atomikos.icatch.log_base_dir", logDir);
        System.setProperty("com.atomikos.icatch.default_jta_timeout", String.valueOf(timeout * 1000L));
        UserTransactionManager utm = new UserTransactionManager();
        utm.setForceShutdown(false);
        return utm;
    }

    @Bean
    PlatformTransactionManager transactionManager(UserTransactionManager utm) {
        return new JtaTransactionManager(new UserTransactionImp(), utm);
    }

    @Bean(destroyMethod = "close")
    AtomikosDataSourceBean accountsDataSource(UserTransactionManager utm) {
        return xa("accountsDb", "jdbc:h2:mem:accounts;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=2000");
    }

    @Bean(destroyMethod = "close")
    AtomikosDataSourceBean merchantsDataSource(UserTransactionManager utm) {
        return xa("merchantsDb", "jdbc:h2:mem:merchants;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=2000");
    }

    @Bean JdbcTemplate accountsDb(AtomikosDataSourceBean accountsDataSource) { return new JdbcTemplate(accountsDataSource); }
    @Bean JdbcTemplate merchantsDb(AtomikosDataSourceBean merchantsDataSource) { return new JdbcTemplate(merchantsDataSource); }

    private AtomikosDataSourceBean xa(String name, String url) {
        AtomikosDataSourceBean ds = new AtomikosDataSourceBean();
        ds.setUniqueResourceName(name);
        ds.setXaDataSourceClassName("org.h2.jdbcx.JdbcDataSource");
        Properties p = new Properties();
        p.setProperty("URL", url);
        p.setProperty("user", "sa");
        ds.setXaProperties(p);
        ds.setPoolSize(5);
        return ds;
    }
}
