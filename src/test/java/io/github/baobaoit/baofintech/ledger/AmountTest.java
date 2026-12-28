package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AmountTest {

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void refusesAValueThatIsNotPositive(long value) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Amount(value))
                .withMessage("amount must be greater than zero: " + value);
    }
}
