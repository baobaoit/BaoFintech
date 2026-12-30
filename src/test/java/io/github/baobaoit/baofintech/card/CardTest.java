package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CardTest {

    @ParameterizedTest
    @CsvSource({
        "false, 2026-12-30, true",
        "false, 2026-12-31, true",
        "false, 2027-01-01, false",
        "true,  2026-12-30, false"
    })
    void isUsableUntilTheEndOfItsLastDayUnlessLocked(boolean locked, LocalDate today, boolean usable) {
        Card card = new Card(new CardToken("card-1"), 1, locked, LocalDate.parse("2026-12-31"));

        assertThat(card.isUsableOn(today)).isEqualTo(usable);
    }

    // JUnit reads a missing value as null and '' as an empty text.
    @ParameterizedTest
    @CsvSource({
        "                   , card token is required",
        "''                 , card token is required",
        "' '                , card token is required",
        "0000 0000 0000 0000, card token must not look like a card number"
    })
    void refusesABadTokenWithoutRepeatingIt(String value, String message) {
        assertThatIllegalArgumentException().isThrownBy(() -> new CardToken(value)).withMessage(message);
    }
}
