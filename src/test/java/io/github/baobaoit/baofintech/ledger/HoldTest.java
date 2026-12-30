package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class HoldTest {

    @Test
    void refusesSwappedAccounts() {
        Account customer = new Account(new AccountId(1), Account.Type.CUSTOMER);
        Account merchant = new Account(new AccountId(2), Account.Type.MERCHANT);
        RequestInfo request = new RequestInfo(
                new TransactionCode("terminal-1", "H1"), new Reason("Coffee"), new Creator("terminal-1"));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Hold(request, merchant, customer, new Amount(80_000)))
                .withMessage("a hold needs a CUSTOMER and a MERCHANT, not MERCHANT and CUSTOMER");
    }
}
