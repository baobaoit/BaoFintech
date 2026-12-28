package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Not {@code @Transactional} on purpose: the ledger would join the transaction of the test, and a
 * missing transaction in the ledger would go unnoticed.
 */
@SpringBootTest
@Testcontainers
class LedgerTest {

    private static final long UNKNOWN_ID = -1;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    Ledger ledger;

    @Autowired
    JdbcClient jdbc;

    long cash;
    long customer;
    long merchant;

    @BeforeEach
    void createAccounts() {
        jdbc.sql("TRUNCATE account, ledger_transaction, ledger_line").update();
        cash = insertAccount("BANK_CASH");
        customer = insertAccount("CUSTOMER");
        merchant = insertAccount("MERCHANT");
    }

    @Test
    void newAccountHasZeroBalance() {
        assertThat(ledger.balanceOf(customer)).isZero();
    }

    @Test
    void depositThenPaymentChangesEachBalance() {
        ledger.post(new Posting(TransactionType.DEPOSIT, "Cash at the counter", "teller-1", cash, customer, 100_000));
        ledger.post(new Posting(TransactionType.PAYMENT, "Coffee", "terminal-1", customer, merchant, 30_000));

        assertThat(ledger.balanceOf(cash)).isEqualTo(100_000);
        assertThat(ledger.balanceOf(customer)).isEqualTo(70_000);
        assertThat(ledger.balanceOf(merchant)).isEqualTo(30_000);
        assertThat(countRows()).isEqualTo(new RowCounts(2, 4));
    }

    @Test
    void leavesNothingWhenTheCreditLineFails() {
        Posting unknownCreditAccount =
                new Posting(TransactionType.DEPOSIT, "Cash at the counter", "teller-1", cash, UNKNOWN_ID, 100_000);

        assertThatThrownBy(() -> ledger.post(unknownCreditAccount))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ledger_line_account_fk");

        assertThat(countRows()).isEqualTo(new RowCounts(0, 0));
    }

    private long insertAccount(String type) {
        return jdbc.sql("INSERT INTO account (type) VALUES (?) RETURNING id")
                .param(type).query(Long.class).single();
    }

    private RowCounts countRows() {
        return jdbc.sql("""
                        SELECT (SELECT count(*) FROM ledger_transaction) AS transactions,
                               (SELECT count(*) FROM ledger_line) AS lines
                        """)
                .query(RowCounts.class).single();
    }

    record RowCounts(long transactions, long lines) {
    }
}
