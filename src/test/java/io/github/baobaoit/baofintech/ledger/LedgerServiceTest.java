package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.baobaoit.baofintech.PostgresTestConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Not {@code @Transactional} on purpose: the service would join the transaction of the test, and a
 * missing transaction in the service would go unnoticed.
 */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
class LedgerServiceTest {

    private static final long UNKNOWN_ID = -1;

    @Autowired
    LedgerService ledger;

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
        ledger.deposit(cash, customer, 100_000, "Counter", "teller-1");
        ledger.payment(customer, merchant, 30_000, "Coffee", "terminal-1");

        assertThat(ledger.balanceOf(cash)).isEqualTo(100_000);
        assertThat(ledger.balanceOf(customer)).isEqualTo(70_000);
        assertThat(ledger.balanceOf(merchant)).isEqualTo(30_000);
    }

    @Test
    void acceptsPaymentOfTheWholeBalance() {
        long deposit = ledger.deposit(cash, customer, 100_000, "Counter", "teller-1");

        PaymentResult result = ledger.payment(customer, merchant, 100_000, "Phone", "terminal-1");

        assertThat(result).isEqualTo(new PaymentResult.Accepted(deposit + 1));
        assertThat(ledger.balanceOf(customer)).isZero();
    }

    @Test
    void refusesPaymentAboveTheBalanceAndWritesNothing() {
        ledger.deposit(cash, customer, 100_000, "Counter", "teller-1");

        PaymentResult result = ledger.payment(customer, merchant, 120_000, "Phone", "terminal-1");

        assertThat(result).isEqualTo(new PaymentResult.Refused());
        assertThat(countRows()).isEqualTo("transactions=1, lines=2");
    }

    @Test
    void refusesUnknownAccountAndWritesNothing() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ledger.deposit(cash, UNKNOWN_ID, 100_000, "Counter", "teller-1"))
                .withMessage("account does not exist: -1");

        assertThat(countRows()).isEqualTo("transactions=0, lines=0");
    }

    @Test
    void leavesNothingWhenTheCreditLineFails() {
        jdbc.sql("ALTER TABLE ledger_line ADD CONSTRAINT test_no_credit CHECK (side <> 'CREDIT')").update();
        try {
            assertThatExceptionOfType(DataIntegrityViolationException.class)
                    .isThrownBy(() -> ledger.deposit(cash, customer, 100_000, "Counter", "teller-1"))
                    .withMessageContaining("test_no_credit");
            assertThat(countRows()).isEqualTo("transactions=0, lines=0");
        } finally {
            jdbc.sql("ALTER TABLE ledger_line DROP CONSTRAINT test_no_credit").update();
        }
    }

    private long insertAccount(String type) {
        return jdbc.sql("INSERT INTO account (type) VALUES (?) RETURNING id").param(type).query(Long.class).single();
    }

    private String countRows() {
        return jdbc.sql("""
                        SELECT format('transactions=%s, lines=%s',
                                      (SELECT count(*) FROM ledger_transaction), (SELECT count(*) FROM ledger_line))
                        """).query(String.class).single();
    }
}
