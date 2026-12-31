package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CardPaymentTest {

    @ParameterizedTest
    @CsvSource({
        "          , A1 , card-1, 1, 'terminal is required, with at most 64 letters, digits and dashes'",
        "terminal-1, ' ', card-1, 1, 'code is required, with at most 64 letters, digits and dashes'",
        "terminal-1, 'A\n1', card-1, 1, 'code is required, with at most 64 letters, digits and dashes'",
        "terminal-1, A1 ,       , 1, card token is required",
        "terminal-1, A1 , card-1, 0, amount must be greater than zero: 0"
    })
    void refusesAnIncompletePayment(String terminal, String code, CardToken token, long amount, String message) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CardPayment(terminal, code, token, 1, amount))
                .withMessage(message);
    }

    @Test
    void acceptsACodeOfAtMost64Characters() {
        CardToken token = new CardToken("card-1");

        assertThatCode(() -> new CardPayment("terminal-1", "A".repeat(64), token, 1, 1)).doesNotThrowAnyException();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CardPayment("terminal-1", "A".repeat(65), token, 1, 1));
    }
}
