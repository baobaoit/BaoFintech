package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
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

    @Test
    void refusesAValueAboveTheLimit() {
        long limit = 1_000_000_000_000L;

        assertThat(new Amount(limit).value()).isEqualTo(limit);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Amount(limit + 1))
                .withMessage("amount must be at most 1000000000000: 1000000000001");
    }
}
