package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LedgerTransactionTest {

    private static final Account CUSTOMER = new Account(new AccountId(1), Account.Type.CUSTOMER);
    private static final Account MERCHANT = new Account(new AccountId(2), Account.Type.MERCHANT);
    private static final Account CASH = new Account(new AccountId(3), Account.Type.BANK_CASH);
    private static final Amount AMOUNT = new Amount(100_000);
    private static final Reason REASON = new Reason("Coffee");
    private static final Creator CREATOR = new Creator("terminal-1");

    @Test
    void depositDebitsBankCashAndCreditsTheCustomer() {
        LedgerTransaction deposit = LedgerTransaction.deposit(CASH, CUSTOMER, AMOUNT, REASON, CREATOR);

        assertThat(deposit.debit()).isEqualTo(CASH);
        assertThat(deposit.credit()).isEqualTo(CUSTOMER);
    }

    @Test
    void paymentDebitsTheCustomerAndCreditsTheMerchant() {
        LedgerTransaction payment = LedgerTransaction.payment(CUSTOMER, MERCHANT, AMOUNT, REASON, CREATOR);

        assertThat(payment.debit()).isEqualTo(CUSTOMER);
        assertThat(payment.credit()).isEqualTo(MERCHANT);
    }

    @Test
    void reversalOfAPaymentMovesTheMoneyBackToTheCustomer() {
        LedgerTransaction payment = LedgerTransaction.payment(CUSTOMER, MERCHANT, AMOUNT, REASON, CREATOR);
        Reason mistake = new Reason("Wrong customer");
        Creator manager = new Creator("manager-1");

        LedgerTransaction reversal = LedgerTransaction.reversal(5, payment, mistake, manager);

        assertThat(reversal).isEqualTo(new LedgerTransaction(
                LedgerTransaction.Type.REVERSAL, mistake, manager, MERCHANT, CUSTOMER, AMOUNT, 5L));
    }

    @Test
    void reversalOfADepositTakesTheMoneyFromTheCustomer() {
        LedgerTransaction deposit = LedgerTransaction.deposit(CASH, CUSTOMER, AMOUNT, REASON, CREATOR);

        LedgerTransaction reversal = LedgerTransaction.reversal(5, deposit, REASON, CREATOR);

        assertThat(reversal.debit()).isEqualTo(CUSTOMER);
        assertThat(reversal.credit()).isEqualTo(CASH);
    }

    @Test
    void refusesToReverseAReversal() {
        LedgerTransaction payment = LedgerTransaction.payment(CUSTOMER, MERCHANT, AMOUNT, REASON, CREATOR);
        LedgerTransaction reversal = LedgerTransaction.reversal(5, payment, REASON, CREATOR);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.reversal(6, reversal, REASON, CREATOR))
                .withMessage("a reversal cannot be reversed: 6");
    }

    @Test
    void onlyAReversalNamesTheTransactionItReverses() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerTransaction(
                        LedgerTransaction.Type.REVERSAL, REASON, CREATOR, MERCHANT, CUSTOMER, AMOUNT, null))
                .withMessage("REVERSAL cannot have reversed transaction null");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerTransaction(
                        LedgerTransaction.Type.PAYMENT, REASON, CREATOR, CUSTOMER, MERCHANT, AMOUNT, 5L))
                .withMessage("PAYMENT cannot have reversed transaction 5");
    }

    @Test
    void refusesSwappedAccounts() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.deposit(CUSTOMER, CASH, AMOUNT, REASON, CREATOR))
                .withMessageStartingWith("DEPOSIT must debit BANK_CASH and credit CUSTOMER");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(MERCHANT, CUSTOMER, AMOUNT, REASON, CREATOR))
                .withMessageStartingWith("PAYMENT must debit CUSTOMER and credit MERCHANT");
    }

    @Test
    void refusesTheSameAccountOnBothSides() {
        Account sameAccount = new Account(new AccountId(1), Account.Type.CUSTOMER);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(CUSTOMER, sameAccount, AMOUNT, REASON, CREATOR))
                .withMessageContaining("same account");
    }

    @ParameterizedTest
    @CsvSource({"99999, false", "100000, true", "100001, true"})
    void isCoveredWhenTheDebitedAccountHoldsAtLeastTheAmount(long balance, boolean covered) {
        LedgerTransaction payment = LedgerTransaction.payment(CUSTOMER, MERCHANT, AMOUNT, REASON, CREATOR);

        assertThat(payment.isCoveredBy(balance)).isEqualTo(covered);
    }
}
