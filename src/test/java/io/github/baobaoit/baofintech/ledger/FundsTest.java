package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FundsTest {

    @ParameterizedTest
    @CsvSource({"49999, 0, false", "50000, 0, true", "129999, 80000, false", "130000, 80000, true"})
    void coversAnAmountWithTheMoneyThatIsNotHeld(long balance, long held, boolean covered) {
        assertThat(new Funds(balance, held).cover(new Amount(50_000))).isEqualTo(covered);
    }
}
