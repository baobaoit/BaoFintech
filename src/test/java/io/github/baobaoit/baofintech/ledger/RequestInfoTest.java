package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class RequestInfoTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void refusesABlankReasonOrCreator(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Reason(blank)).withMessage("reason is required");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Creator(blank)).withMessage("creator is required");
    }
}
