package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AccountTest {

    @Test
    void debitRaisesBankCashAndCreditLowersIt() {
        Account cash = new Account(new AccountId(1), Account.Type.BANK_CASH);

        assertThat(cash.balance(100_000, 30_000)).isEqualTo(70_000);
    }

    @ParameterizedTest
    @EnumSource(names = {"CUSTOMER", "MERCHANT"})
    void creditRaisesMoneyTheBankOwesAndDebitLowersIt(Account.Type type) {
        Account account = new Account(new AccountId(1), type);

        assertThat(account.balance(30_000, 100_000)).isEqualTo(70_000);
    }
}
