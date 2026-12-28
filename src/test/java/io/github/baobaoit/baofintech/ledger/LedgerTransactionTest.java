package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
                .withMessageStartingWith("DEPOSIT must debit BANK_CASH and credit CUSTOMER");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(MERCHANT, CUSTOMER, 30_000, "Coffee", "terminal-1"))
                .withMessageStartingWith("PAYMENT must debit CUSTOMER and credit MERCHANT");
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void refusesAmountThatIsNotPositive(long amount) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(CUSTOMER, MERCHANT, amount, "Coffee", "terminal-1"))
                .withMessageContaining("amount");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void refusesMissingReason(String reason) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(CUSTOMER, MERCHANT, 30_000, reason, "terminal-1"))
                .withMessageContaining("reason");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void refusesMissingCreator(String createdBy) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(CUSTOMER, MERCHANT, 30_000, "Coffee", createdBy))
                .withMessageContaining("createdBy");
    }

    @Test
    void refusesTheSameAccountOnBothSides() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(CUSTOMER, CUSTOMER, 30_000, "Coffee", "terminal-1"))
                .withMessageContaining("same account");
    }

    @ParameterizedTest
    @CsvSource({"99999, false", "100000, true", "100001, true"})
    void isCoveredWhenTheDebitedAccountHoldsAtLeastTheAmount(long balance, boolean covered) {
        LedgerTransaction payment = LedgerTransaction.payment(CUSTOMER, MERCHANT, 100_000, "Phone", "terminal-1");

        assertThat(payment.isCoveredBy(balance)).isEqualTo(covered);
    }
}
