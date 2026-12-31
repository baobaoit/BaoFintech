package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class LedgerTransactionTest {

    private static final Account CUSTOMER = new Account(new AccountId(1), Account.Type.CUSTOMER);
    private static final Account MERCHANT = new Account(new AccountId(2), Account.Type.MERCHANT);
    private static final Account CASH = new Account(new AccountId(3), Account.Type.BANK_CASH);
    private static final Amount AMOUNT = new Amount(100_000);
    private static final Reason REASON = new Reason("Coffee");
    private static final Creator CREATOR = new Creator("terminal-1");
    private static final RequestInfo REQUEST =
            new RequestInfo(new TransactionCode("terminal-1", "A1"), REASON, CREATOR);

    @Test
    void depositDebitsBankCashAndCreditsTheCustomer() {
        LedgerTransaction deposit = LedgerTransaction.deposit(REQUEST, CASH, CUSTOMER, AMOUNT);

        assertThat(deposit.debit()).isEqualTo(CASH);
        assertThat(deposit.credit()).isEqualTo(CUSTOMER);
    }

    @Test
    void paymentDebitsTheCustomerAndCreditsTheMerchant() {
        LedgerTransaction payment = LedgerTransaction.payment(REQUEST, CUSTOMER, MERCHANT, AMOUNT);

        assertThat(payment.debit()).isEqualTo(CUSTOMER);
        assertThat(payment.credit()).isEqualTo(MERCHANT);
    }

    @Test
    void reversalOfAPaymentMovesTheMoneyBackToTheCustomer() {
        LedgerTransaction payment = LedgerTransaction.payment(REQUEST, CUSTOMER, MERCHANT, AMOUNT);
        Reason mistake = new Reason("Wrong customer");
        Creator manager = new Creator("manager-1");
        RequestInfo request = new RequestInfo(new TransactionCode("office", "R1"), mistake, manager);

        LedgerTransaction reversal = LedgerTransaction.reversal(request, 5, payment);

        assertThat(reversal).isEqualTo(new LedgerTransaction(
                LedgerTransaction.Type.REVERSAL, mistake, manager, MERCHANT, CUSTOMER, AMOUNT, 5L, null));
    }

    @Test
    void reversalOfADepositTakesTheMoneyFromTheCustomer() {
        LedgerTransaction deposit = LedgerTransaction.deposit(REQUEST, CASH, CUSTOMER, AMOUNT);

        LedgerTransaction reversal = LedgerTransaction.reversal(REQUEST, 5, deposit);

        assertThat(reversal.debit()).isEqualTo(CUSTOMER);
        assertThat(reversal.credit()).isEqualTo(CASH);
    }

    @Test
    void refusesToReverseAReversal() {
        LedgerTransaction payment = LedgerTransaction.payment(REQUEST, CUSTOMER, MERCHANT, AMOUNT);
        LedgerTransaction reversal = LedgerTransaction.reversal(REQUEST, 5, payment);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.reversal(REQUEST, 6, reversal))
                .withMessage("a reversal cannot be reversed: 6");
    }

    @Test
    void onlyAReversalNamesTheTransactionItReverses() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerTransaction(
                        LedgerTransaction.Type.REVERSAL, REASON, CREATOR, MERCHANT, CUSTOMER, AMOUNT, null, null))
                .withMessage("REVERSAL cannot have reversed transaction null");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerTransaction(
                        LedgerTransaction.Type.PAYMENT, REASON, CREATOR, CUSTOMER, MERCHANT, AMOUNT, 5L, null))
                .withMessage("PAYMENT cannot have reversed transaction 5");
    }

    @Test
    void collectionMovesPartOfAHoldToItsMerchant() {
        LedgerTransaction collection = collect(MERCHANT.id(), 60_000);

        assertThat(collection).isEqualTo(new LedgerTransaction(LedgerTransaction.Type.COLLECTION,
                REASON, CREATOR, CUSTOMER, MERCHANT, new Amount(60_000), null, 5L));
    }

    @Test
    void refusesToCollectMoreThanTheHold() {
        assertThat(collect(MERCHANT.id(), 100_000).amount()).isEqualTo(AMOUNT);
        assertThatIllegalArgumentException().isThrownBy(() -> collect(MERCHANT.id(), 100_001))
                .withMessage("cannot collect 100001 from a hold of 100000");
    }

    // The same answer as for an unknown hold, so that nobody can find out what others hold.
    @Test
    void hidesAHoldFromAnotherMerchant() {
        assertThatIllegalArgumentException().isThrownBy(() -> collect(new AccountId(9), 60_000))
                .withMessage("hold does not exist: 5");
    }

    @Test
    void onlyACollectionNamesTheHoldItCollects() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LedgerTransaction(
                        LedgerTransaction.Type.PAYMENT, REASON, CREATOR, CUSTOMER, MERCHANT, AMOUNT, null, 5L))
                .withMessage("PAYMENT cannot have collected hold 5");
    }

    private static LedgerTransaction collect(AccountId merchant, long amount) {
        Hold hold = new Hold(REASON, CREATOR, CUSTOMER, MERCHANT, AMOUNT);
        return LedgerTransaction.collection(REQUEST, new HoldId(5), hold, merchant, new Amount(amount));
    }

    @Test
    void refusesSwappedAccounts() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.deposit(REQUEST, CUSTOMER, CASH, AMOUNT))
                .withMessageStartingWith("DEPOSIT must debit BANK_CASH and credit CUSTOMER");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(REQUEST, MERCHANT, CUSTOMER, AMOUNT))
                .withMessageStartingWith("PAYMENT must debit CUSTOMER and credit MERCHANT");
    }

    @Test
    void refusesTheSameAccountOnBothSides() {
        Account sameAccount = new Account(new AccountId(1), Account.Type.CUSTOMER);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> LedgerTransaction.payment(REQUEST, CUSTOMER, sameAccount, AMOUNT))
                .withMessageContaining("same account");
    }
}
