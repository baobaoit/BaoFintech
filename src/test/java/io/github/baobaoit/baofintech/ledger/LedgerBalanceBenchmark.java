package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import java.util.Arrays;
import java.util.function.IntConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Measures reading a balance and moving money. {@code ./mvnw verify} skips it, because the class
 * name does not end in Test: it is slow, and its numbers depend on the machine. Run it with
 * {@code ./mvnw test -Dtest=LedgerBalanceBenchmark} while nothing else is running.
 */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
class LedgerBalanceBenchmark {

    private static final int WARM_UP_RUNS = 10;
    private static final int RUNS = 51;
    private static final AccountId MERCHANT = new AccountId(1);
    private static final AccountId CUSTOMER = new AccountId(2);
    private static final AccountId CASH = new AccountId(100_002);

    @Autowired
    LedgerService ledger;

    @Autowired
    JdbcClient jdbc;

    /**
     * Saves 1 million holds of 1,000 VND, 10 for each of 100,000 customers, all collected by one
     * merchant. The customers never deposit, so their balances are below zero, which does not change
     * how they are read.
     */
    @BeforeEach
    void insertCollectedHolds() {
        jdbc.sql("TRUNCATE account, ledger_transaction RESTART IDENTITY CASCADE").update();
        jdbc.sql("INSERT INTO account (type) VALUES ('MERCHANT')").update();
        jdbc.sql("INSERT INTO account (type) SELECT 'CUSTOMER' FROM generate_series(1, 100000)").update();
        jdbc.sql("INSERT INTO account (type) VALUES ('BANK_CASH')").update();
        // Foreign key checks would take a minute, and every id below exists.
        jdbc.sql("ALTER TABLE hold DISABLE TRIGGER ALL").update();
        jdbc.sql("""
                INSERT INTO hold (customer_id, merchant_id, amount, reason, created_by, expires_at)
                SELECT 2 + number % 100000, 1, 1000, 'Coffee', 'terminal-1', now() + interval '7 days'
                FROM generate_series(1, 1000000) AS number
                """).update();
        jdbc.sql("ALTER TABLE hold ENABLE TRIGGER ALL").update();
        jdbc.sql("ALTER TABLE ledger_transaction DISABLE TRIGGER ALL").update();
        jdbc.sql("""
                INSERT INTO ledger_transaction (type, reason, created_by, collected_hold_id)
                SELECT 'COLLECTION', 'Coffee', 'merchant-1', id FROM hold ORDER BY id
                """).update();
        jdbc.sql("ALTER TABLE ledger_transaction ENABLE TRIGGER ALL").update();
        jdbc.sql("ALTER TABLE ledger_line DISABLE TRIGGER ALL").update();
        // In the order of real payments, so the lines of one account are spread over the table.
        jdbc.sql("""
                INSERT INTO ledger_line (transaction_id, account_id, side, amount)
                SELECT id, CASE side WHEN 'DEBIT' THEN 2 + id % 100000 ELSE 1 END, side, 1000
                FROM ledger_transaction CROSS JOIN (VALUES ('DEBIT'), ('CREDIT')) AS sides (side)
                ORDER BY id
                """).update();
        jdbc.sql("ALTER TABLE ledger_line ENABLE TRIGGER ALL").update();
        jdbc.sql("VACUUM ANALYZE").update();
        jdbc.sql("CHECKPOINT").update();
    }

    @Test
    void readsBalancesAndMovesMoney() {
        measure("Read merchant, 1,000,000 lines",
                run -> assertThat(ledger.balanceOf(MERCHANT)).isEqualTo(1_000_000_000));
        measure("Read customer, 10 lines",
                run -> assertThat(ledger.balanceOf(CUSTOMER)).isEqualTo(-10_000));
        // Only writes. A payment and a hold also read the balance and the holds of the customer.
        measure("Deposit",
                run -> ledger.deposit(request("D" + run), CASH, CUSTOMER, new Amount(100_000)));
        measure("Payment",
                run -> assertThat(ledger.payment(request("P" + run), CUSTOMER, MERCHANT, new Amount(1_000)))
                        .isInstanceOf(TransactionResult.Accepted.class));
        measure("Hold",
                run -> assertThat(ledger.hold(request("H" + run), CUSTOMER, MERCHANT, new Amount(1_000)))
                        .isInstanceOf(HoldResult.Accepted.class));
    }

    private static RequestInfo request(String code) {
        return new RequestInfo(
                new TransactionCode("benchmark", code), new Reason("Coffee"), new Creator("benchmark"));
    }

    private static void measure(String name, IntConsumer action) {
        double[] millis = new double[RUNS];
        for (int run = -WARM_UP_RUNS; run < RUNS; run++) {
            long start = System.nanoTime();
            action.accept(run);
            double elapsed = (System.nanoTime() - start) / 1e6;
            if (run >= 0) {
                millis[run] = elapsed;
            }
        }
        Arrays.sort(millis);
        System.out.printf("%s: median %.2f ms, from %.2f to %.2f ms%n",
                name, millis[RUNS / 2], millis[0], millis[RUNS - 1]);
    }
}
