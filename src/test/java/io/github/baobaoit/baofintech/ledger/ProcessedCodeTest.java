package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ProcessedCodeTest {

    private static final RequestInfo REQUEST = new RequestInfo(
            new TransactionCode("terminal-1", "A1"), new Reason("Coffee"), new Creator("terminal-1"));
    private static final Account CUSTOMER = new Account(new AccountId(1), Account.Type.CUSTOMER);
    private static final Account MERCHANT = new Account(new AccountId(2), Account.Type.MERCHANT);
    private static final Amount AMOUNT = new Amount(80_000);
    private static final Hold HOLD = new Hold(REQUEST.reason(), REQUEST.creator(), CUSTOMER, MERCHANT, AMOUNT);
    private static final LedgerTransaction PAYMENT =
            LedgerTransaction.payment(REQUEST, CUSTOMER, MERCHANT, AMOUNT);

    @Test
    void tellsAHoldFromAPaymentOfTheSameAmount() {
        ProcessedCode hold = ProcessedCode.of(HOLD, 5L);
        ProcessedCode payment = ProcessedCode.of(PAYMENT, 5L);

        assertThat(hold.isFor(HOLD)).isTrue();
        assertThat(hold.isFor(PAYMENT)).isFalse();
        assertThat(payment.isFor(HOLD)).isFalse();
    }

    @Test
    void tellsCollectionsOfTwoHoldsApart() {
        LedgerTransaction first = LedgerTransaction.collection(REQUEST, new HoldId(5), HOLD, MERCHANT.id(), AMOUNT);
        LedgerTransaction second = LedgerTransaction.collection(REQUEST, new HoldId(6), HOLD, MERCHANT.id(), AMOUNT);

        assertThat(ProcessedCode.of(first, 7L).isFor(first)).isTrue();
        assertThat(ProcessedCode.of(first, 7L).isFor(second)).isFalse();
    }

    @Test
    void remembersWhetherTheMoneyIsHeld() {
        assertThat(ProcessedCode.of(HOLD, 5L).holdResult()).isEqualTo(new HoldResult.Accepted(new HoldId(5)));
        assertThat(ProcessedCode.of(HOLD, null).holdResult()).isEqualTo(new HoldResult.Refused());
    }
}
