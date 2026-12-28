package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AccountTest {

    @Test
    void debitRaisesBankCashAndCreditLowersIt() {
        Account cash = new Account(1, Account.Type.BANK_CASH);

        assertThat(cash.balance(100_000, 30_000)).isEqualTo(70_000);
    }
}
