package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The database itself must refuse bad lines, even when the Java code has a bug. */
@SpringBootTest
@Testcontainers
@Transactional
class LedgerSchemaTest {

    private static final long UNKNOWN_ID = -1;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    JdbcClient jdbc;

    long cash;
    long customer;
    long deposit;

    @BeforeEach
    void createDeposit() {
        cash = insertAccount("BANK_CASH");
        customer = insertAccount("CUSTOMER");
        deposit = jdbc.sql("""
                        INSERT INTO ledger_transaction (type, reason, created_by)
                        VALUES ('DEPOSIT', 'Cash at the counter', 'teller-1') RETURNING id
                        """)
                .query(Long.class).single();
    }

    @Test
    void acceptsOneDebitAndOneCredit() {
        insertLine(deposit, cash, "DEBIT", 100_000);
        insertLine(deposit, customer, "CREDIT", 100_000);

        long lines = jdbc.sql("SELECT count(*) FROM ledger_line WHERE transaction_id = ?")
                .param(deposit).query(Long.class).single();
        assertThat(lines).isEqualTo(2);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void refusesAmountThatIsNotPositive(long amount) {
        assertRefused("ledger_line_amount_positive", () -> insertLine(deposit, cash, "DEBIT", amount));
    }

    @Test
    void refusesSecondDebitInOneTransaction() {
        insertLine(deposit, cash, "DEBIT", 100_000);

        assertRefused("ledger_line_one_per_side", () -> insertLine(deposit, customer, "DEBIT", 100_000));
    }

    @Test
    void refusesUnknownSide() {
        assertRefused("ledger_line_side_known", () -> insertLine(deposit, cash, "OTHER", 100_000));
    }

    @Test
    void refusesUnknownAccount() {
        assertRefused("ledger_line_account_fk", () -> insertLine(deposit, UNKNOWN_ID, "DEBIT", 100_000));
    }

    @Test
    void refusesUnknownTransaction() {
        assertRefused("ledger_line_transaction_fk", () -> insertLine(UNKNOWN_ID, cash, "DEBIT", 100_000));
    }

    private long insertAccount(String type) {
        return jdbc.sql("INSERT INTO account (type) VALUES (?) RETURNING id")
                .param(type).query(Long.class).single();
    }

    private void insertLine(long transactionId, long accountId, String side, long amount) {
        jdbc.sql("INSERT INTO ledger_line (transaction_id, account_id, side, amount) VALUES (?, ?, ?, ?)")
                .params(transactionId, accountId, side, amount).update();
    }

    private static void assertRefused(String constraint, Runnable insert) {
        assertThatThrownBy(insert::run)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }
}
