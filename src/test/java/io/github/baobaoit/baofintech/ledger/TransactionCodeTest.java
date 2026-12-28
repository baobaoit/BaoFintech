package io.github.baobaoit.baofintech.ledger;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TransactionCodeTest {

    @ParameterizedTest
    @CsvSource({", A1, senderId", "' ', A1, senderId", "terminal-1, , value", "terminal-1, ' ', value"})
    void refusesAMissingPart(String senderId, String value, String missing) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TransactionCode(senderId, value))
                .withMessage(missing + " is required");
    }
}
