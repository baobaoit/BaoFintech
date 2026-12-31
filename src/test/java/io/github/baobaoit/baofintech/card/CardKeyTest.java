package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.security.GeneralSecurityException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CardKeyTest {

    private static final String SIGNED_TEXT = "terminal-1\nA1\ncard-1\n3\n80000\n1798596000";

    TestCard card;

    @BeforeEach
    void createCard() throws GeneralSecurityException {
        card = TestCard.create();
    }

    @ParameterizedTest
    @CsvSource({
        "terminal-1, A1, card-1, 3, 80000, 1798596000, true",
        "terminal-2, A1, card-1, 3, 80000, 1798596000, false",
        "terminal-1, A2, card-1, 3, 80000, 1798596000, false",
        "terminal-1, A1, card-2, 3, 80000, 1798596000, false",
        "terminal-1, A1, card-1, 4, 80000, 1798596000, false",
        "terminal-1, A1, card-1, 3, 80001, 1798596000, false",
        "terminal-1, A1, card-1, 3, 80000, 1798596001, false"
    })
    void acceptsOnlyThePaymentThatTheCardSigned(String terminal, String code, CardToken token, long merchant,
            long amount, long signedAt, boolean accepted) {
        CardPayment payment = new CardPayment(terminal, code, token, merchant, amount);

        assertThat(bankKey().signed(payment, new CardSignature(signedAt, card.sign(SIGNED_TEXT)))).isEqualTo(accepted);
    }

    @Test
    void refusesTheSignatureOfAnotherCard() throws GeneralSecurityException {
        String signature = card.sign(SIGNED_TEXT);
        createCard();

        assertThat(bankKey().signed(payment(), new CardSignature(1798596000, signature))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AAAA", "not base64!"})
    void refusesATextThatIsNoSignature(String text) {
        assertThat(bankKey().signed(payment(), new CardSignature(1798596000, text))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AAAA", "not base64!"})
    void failsWhenTheBankSavedABrokenKey(String text) {
        assertThatIllegalStateException().isThrownBy(() -> CardKey.parse(text));
    }

    private static CardPayment payment() {
        return new CardPayment("terminal-1", "A1", new CardToken("card-1"), 3, 80_000);
    }

    private CardKey bankKey() {
        return CardKey.parse(card.publicKey());
    }
}
