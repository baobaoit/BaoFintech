package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CardSignatureTest {

    // The largest numbers would overflow and look recent in a careless comparison.
    @ParameterizedTest
    @CsvSource({
        "1000, true", "700, true", "699, false", "1300, true", "1301, false",
        "-9223372036854775808, false", "-9223372036854774808, false", "9223372036854775807, false"
    })
    void isRecentForFiveMinutesInBothDirections(long signedAt, boolean recent) {
        assertThat(new CardSignature(signedAt, "AAAA").isRecentAt(Instant.ofEpochSecond(1000))).isEqualTo(recent);
    }

    @Test
    void refusesAMissingSignature() {
        assertThatIllegalArgumentException().isThrownBy(() -> new CardSignature(1000, " "))
                .withMessage("signature is required");
    }
}
