package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CardTest {

    // Midnight in Vietnam is 17:00 in UTC.
    @ParameterizedTest
    @CsvSource({
        "false, 2026-12-31T16:59:59Z, true",
        "false, 2026-12-31T17:00:00Z, false",
        "true,  2026-12-31T16:59:59Z, false"
    })
    void isUsableUntilTheEndOfItsLastDayInVietnamUnlessLocked(boolean locked, Instant now, boolean usable) {
        Card card = new Card(new CardToken("card-1"), 1, locked, LocalDate.parse("2026-12-31"), null);

        assertThat(card.isUsableAt(now)).isEqualTo(usable);
    }

    // JUnit reads a missing value as null and '' as an empty text.
    @ParameterizedTest
    @CsvSource({
        "                   , 'card token is required, with at most 64 letters, digits and dashes'",
        "''                 , 'card token is required, with at most 64 letters, digits and dashes'",
        "' '                , 'card token is required, with at most 64 letters, digits and dashes'",
        "0000 0000 0000 0000, card token must not look like a card number"
    })
    void refusesABadTokenWithoutRepeatingIt(String value, String message) {
        assertThatIllegalArgumentException().isThrownBy(() -> new CardToken(value)).withMessage(message);
    }
}
