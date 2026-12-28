package io.github.baobaoit.baofintech.ledger;

import static io.github.baobaoit.baofintech.ledger.LedgerTransaction.Type.PAYMENT;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class LedgerTransactionTest {

    private static final long CUSTOMER = 1;
    private static final long MERCHANT = 2;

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
