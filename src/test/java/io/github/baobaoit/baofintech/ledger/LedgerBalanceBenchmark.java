package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Measures how long it takes to read a balance. {@code ./mvnw verify} skips it, because the class
 * name does not end in Test: it is slow, and its numbers depend on the machine. Run it with
 * {@code ./mvnw test -Dtest=LedgerBalanceBenchmark} while nothing else is running.
 */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
class LedgerBalanceBenchmark {

    private static final int WARM_UP_RUNS = 5;
    private static final int RUNS = 11;
    private static final AccountId MERCHANT = new AccountId(1);
    private static final AccountId CUSTOMER = new AccountId(2);

    @Autowired
    LedgerService ledger;

    @Autowired
    JdbcClient jdbc;

    /**
     * Saves 1 million payments of 1,000 VND from 100,000 customers to one merchant. The customers
     * never deposit, so their balances are below zero, which does not change how they are read.
     */
    @BeforeEach
    void insertPayments() {
        jdbc.sql("TRUNCATE account, ledger_transaction, ledger_line, processed_code RESTART IDENTITY").update();
        jdbc.sql("INSERT INTO account (type) VALUES ('MERCHANT')").update();
        jdbc.sql("INSERT INTO account (type) SELECT 'CUSTOMER' FROM generate_series(1, 100000)").update();
        jdbc.sql("""
                INSERT INTO ledger_transaction (type, reason, created_by)
                SELECT 'PAYMENT', 'Coffee', 'terminal-1' FROM generate_series(1, 1000000)
                """).update();
        // In the order of real payments, so the lines of one account are spread over the table.
        jdbc.sql("""
                INSERT INTO ledger_line (transaction_id, account_id, side, amount)
                SELECT id, CASE side WHEN 'DEBIT' THEN 2 + id % 100000 ELSE 1 END, side, 1000
                FROM ledger_transaction CROSS JOIN (VALUES ('DEBIT'), ('CREDIT')) AS sides (side)
                ORDER BY id
                """).update();
        jdbc.sql("VACUUM ANALYZE").update();
        jdbc.sql("CHECKPOINT").update();
    }

    @Test
    void readsBalances() {
        measure("Merchant with 1,000,000 lines", MERCHANT, 1_000_000_000);
        measure("Customer with 10 lines", CUSTOMER, -10_000);
    }

    private void measure(String name, AccountId account, long expectedBalance) {
        double[] millis = new double[RUNS];
        for (int run = -WARM_UP_RUNS; run < RUNS; run++) {
            long start = System.nanoTime();
            long balance = ledger.balanceOf(account);
            double elapsed = (System.nanoTime() - start) / 1e6;
            assertThat(balance).isEqualTo(expectedBalance);
            if (run >= 0) {
                millis[run] = elapsed;
            }
        }
        Arrays.sort(millis);
        System.out.printf("%s: median %.1f ms, from %.1f to %.1f ms%n",
                name, millis[RUNS / 2], millis[0], millis[RUNS - 1]);
    }
}
