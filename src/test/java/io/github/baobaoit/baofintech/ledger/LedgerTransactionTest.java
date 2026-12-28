package io.github.baobaoit.baofintech.ledger;

import static io.github.baobaoit.baofintech.ledger.LedgerTransaction.Type.PAYMENT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class LedgerTransactionTest {

    private static final Account CUSTOMER = new Account(1, Account.Type.CUSTOMER);
    private static final Account MERCHANT = new Account(2, Account.Type.MERCHANT);
    private static final Account CASH = new Account(3, Account.Type.BANK_CASH);

    @Test
    void depositDebitsBankCashAndCreditsTheCustomer() {
        LedgerTransaction deposit = LedgerTransaction.deposit(CASH, CUSTOMER, 100_000, "Counter", "teller-1");

        assertThat(deposit.debit()).isEqualTo(CASH);
        assertThat(deposit.credit()).isEqualTo(CUSTOMER);
    }

    @Test
    void paymentDebitsTheCustomerAndCreditsTheMerchant() {
        LedgerTransaction payment = LedgerTransaction.payment(CUSTOMER, MERCHANT, 30_000, "Coffee", "terminal-1");

        assertThat(payment.debit()).isEqualTo(CUSTOMER);
        assertThat(payment.credit()).isEqualTo(MERCHANT);
    }

    @Test
    void refusesSwappedAccounts() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.deposit(CUSTOMER, CASH, 100_000, "Counter", "teller-1"))
                .withMessage("DEPOSIT must debit BANK_CASH and credit CUSTOMER, not debit CUSTOMER and credit BANK_CASH");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(MERCHANT, CUSTOMER, 30_000, "Coffee", "terminal-1"))
                .withMessageStartingWith("PAYMENT must debit CUSTOMER and credit MERCHANT");
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void refusesAmountThatIsNotPositive(long amount) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerTransaction(PAYMENT, "Coffee", "terminal-1", CUSTOMER, MERCHANT, amount))
                .withMessageContaining("amount");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void refusesMissingReason(String reason) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerTransaction(PAYMENT, reason, "terminal-1", CUSTOMER, MERCHANT, 30_000))
                .withMessageContaining("reason");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void refusesMissingCreator(String createdBy) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerTransaction(PAYMENT, "Coffee", createdBy, CUSTOMER, MERCHANT, 30_000))
                .withMessageContaining("createdBy");
    }

    @Test
    void refusesTheSameAccountOnBothSides() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerTransaction(PAYMENT, "Coffee", "terminal-1", CUSTOMER, CUSTOMER, 30_000))
                .withMessageContaining("same account");
    }
}
