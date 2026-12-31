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
    private static final Long NO_TRANSACTION = null;
    private static final Long NO_HOLD = null;

    @Autowired
    JdbcClient jdbc;

    long cash;
    long customer;
    long merchant;
    long deposit;

    @BeforeEach
    void createDeposit() {
        jdbc.sql("TRUNCATE account, ledger_transaction CASCADE").update();
        cash = insertAccount("BANK_CASH");
        customer = insertAccount("CUSTOMER");
        merchant = insertAccount("MERCHANT");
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

    @Test
    void acceptsAHoldWithItsCode() {
        long hold = insertHold(customer, merchant, 80_000, "7 days");

        assertThatCode(() -> insertCode("HOLD", NO_TRANSACTION, hold)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void refusesAHoldWithAnAmountThatIsNotPositive(long amount) {
        assertRefused("hold_amount_positive", () -> insertHold(customer, merchant, amount, "7 days"));
    }

    @Test
    void refusesAHoldThatEndsBeforeItStarts() {
        assertRefused("hold_ends_after_start", () -> insertHold(customer, merchant, 80_000, "-1 day"));
    }

    @Test
    void refusesAHoldOfAnUnknownCustomer() {
        assertRefused("hold_customer_fk", () -> insertHold(UNKNOWN_ID, merchant, 80_000, "7 days"));
    }

    @Test
    void refusesAHoldForAnUnknownMerchant() {
        assertRefused("hold_merchant_fk", () -> insertHold(customer, UNKNOWN_ID, 80_000, "7 days"));
    }

    @Test
    void refusesACodeWithAnUnknownHold() {
        assertRefused("processed_code_hold_fk", () -> insertCode("HOLD", NO_TRANSACTION, UNKNOWN_ID));
    }

    @Test
    void refusesAHoldCodeThatMovedMoney() {
        assertRefused("processed_code_hold_link", () -> insertCode("HOLD", deposit, NO_HOLD));
    }

    @Test
    void refusesADepositCodeThatHoldsMoney() {
        long hold = insertHold(customer, merchant, 80_000, "7 days");

        assertRefused("processed_code_hold_link", () -> insertCode("DEPOSIT", deposit, hold));
    }

    @Test
    void refusesASecondCollectionOfTheSameHold() {
        long hold = insertHold(customer, merchant, 80_000, "7 days");
        insertCollection("COLLECTION", hold);

        assertRefused("ledger_transaction_collected_once", () -> insertCollection("COLLECTION", hold));
    }

    @Test
    void refusesACollectionWithoutAHold() {
        assertRefused("ledger_transaction_collection_link", () -> insertCollection("COLLECTION", NO_HOLD));
    }

    @Test
    void refusesAPaymentThatCollectsAHold() {
        long hold = insertHold(customer, merchant, 80_000, "7 days");

        assertRefused("ledger_transaction_collection_link", () -> insertCollection("PAYMENT", hold));
    }

    @Test
    void refusesACollectionOfAnUnknownHold() {
        assertRefused("ledger_transaction_collected_fk", () -> insertCollection("COLLECTION", UNKNOWN_ID));
    }

    @Test
    void acceptsACollectionCodeWithItsHoldAndTransaction() {
        long hold = insertHold(customer, merchant, 80_000, "7 days");
        long collection = insertCollection("COLLECTION", hold);

        assertThatCode(() -> insertCode("COLLECTION", collection, hold)).doesNotThrowAnyException();
    }

    @Test
    void refusesACollectionCodeWithoutAHold() {
        assertRefused("processed_code_hold_link", () -> insertCode("COLLECTION", NO_TRANSACTION, NO_HOLD));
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

    private long insertCollection(String type, Long holdId) {
        return jdbc.sql("""
                        INSERT INTO ledger_transaction (type, reason, created_by, collected_hold_id)
                        VALUES (?, 'Coffee', 'merchant-1', ?) RETURNING id
                        """)
                .params(type, holdId).query(Long.class).single();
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

    private long insertHold(long customerId, long merchantId, long amount, String duration) {
        return jdbc.sql("""
                        INSERT INTO hold (customer_id, merchant_id, amount, reason, created_by, expires_at)
                        VALUES (?, ?, ?, 'Coffee', 'terminal-1', now() + ?::interval) RETURNING id
                        """)
                .params(customerId, merchantId, amount, duration).query(Long.class).single();
    }

    private void insertCode(String type, Long transactionId, Long holdId) {
        jdbc.sql("""
                        INSERT INTO processed_code
                            (sender_id, code, type, debit_account_id, credit_account_id, amount,
                             transaction_id, hold_id)
                        VALUES ('terminal-1', 'H1', ?, ?, ?, 80000, ?, ?)
                        """)
                .params(type, customer, merchant, transactionId, holdId).update();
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
