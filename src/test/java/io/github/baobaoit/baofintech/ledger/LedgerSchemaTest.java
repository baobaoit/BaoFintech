package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** The database itself must refuse bad rows, even when the Java code has a bug. */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
@Transactional
class LedgerSchemaTest {

    private static final long UNKNOWN_ID = -1;
    private static final Long REFUSED = null;
    private static final Long NOTHING_REVERSED = null;

    @Autowired
    JdbcClient jdbc;

    long cash;
    long customer;
    long deposit;

    @BeforeEach
    void createDeposit() {
        cash = insertAccount("BANK_CASH");
        customer = insertAccount("CUSTOMER");
        deposit = insertTransaction("DEPOSIT", NOTHING_REVERSED);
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

    @Test
    void refusesTheSameCodeFromTheSameSender() {
        insertCode("teller-1", "A1", deposit);

        assertRefused("processed_code_pk", () -> insertCode("teller-1", "A1", REFUSED));
    }

    @Test
    void acceptsTheSameCodeFromAnotherSender() {
        insertCode("teller-1", "A1", deposit);

        assertThatCode(() -> insertCode("teller-2", "A1", REFUSED)).doesNotThrowAnyException();
    }

    @Test
    void refusesACodeWithAnUnknownTransaction() {
        assertRefused("processed_code_transaction_fk", () -> insertCode("teller-1", "A1", UNKNOWN_ID));
    }

    @Test
    void refusesASecondReversalOfTheSameTransaction() {
        insertTransaction("REVERSAL", deposit);

        assertRefused("ledger_transaction_reversed_once", () -> insertTransaction("REVERSAL", deposit));
    }

    @Test
    void refusesAReversalThatReversesNothing() {
        assertRefused("ledger_transaction_reversal_link", () -> insertTransaction("REVERSAL", NOTHING_REVERSED));
    }

    @Test
    void refusesADepositThatReversesATransaction() {
        assertRefused("ledger_transaction_reversal_link", () -> insertTransaction("DEPOSIT", deposit));
    }

    @Test
    void refusesAReversalOfAnUnknownTransaction() {
        assertRefused("ledger_transaction_reversed_fk", () -> insertTransaction("REVERSAL", UNKNOWN_ID));
    }

    @Test
    void refusesAReversalCodeThatReversesNothing() {
        assertRefused("processed_code_reversal_link", () -> insertReversalCode(NOTHING_REVERSED));
    }

    @Test
    void refusesAReversalCodeOfAnUnknownTransaction() {
        assertRefused("processed_code_reversed_fk", () -> insertReversalCode(UNKNOWN_ID));
    }

    private long insertAccount(String type) {
        return jdbc.sql("INSERT INTO account (type) VALUES (?) RETURNING id")
                .param(type).query(Long.class).single();
    }

    private long insertTransaction(String type, Long reversedId) {
        return jdbc.sql("""
                        INSERT INTO ledger_transaction (type, reason, created_by, reversed_transaction_id)
                        VALUES (?, 'Cash at the counter', 'teller-1', ?) RETURNING id
                        """)
                .params(type, reversedId).query(Long.class).single();
    }

    private void insertLine(long transactionId, long accountId, String side, long amount) {
        jdbc.sql("INSERT INTO ledger_line (transaction_id, account_id, side, amount) VALUES (?, ?, ?, ?)")
                .params(transactionId, accountId, side, amount).update();
    }

    private void insertCode(String senderId, String code, Long transactionId) {
        jdbc.sql("""
                        INSERT INTO processed_code
                            (sender_id, code, type, debit_account_id, credit_account_id, amount, transaction_id)
                        VALUES (?, ?, 'DEPOSIT', ?, ?, 100000, ?)
                        """)
                .params(senderId, code, cash, customer, transactionId).update();
    }

    private void insertReversalCode(Long reversedId) {
        jdbc.sql("""
                        INSERT INTO processed_code
                            (sender_id, code, type, debit_account_id, credit_account_id, amount,
                             reversed_transaction_id)
                        VALUES ('teller-1', 'R1', 'REVERSAL', ?, ?, 100000, ?)
                        """)
                .params(customer, cash, reversedId).update();
    }

    private static void assertRefused(String constraint, Runnable insert) {
        assertThatThrownBy(insert::run)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }
}
