package io.github.baobaoit.baofintech.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CardKeyTest {

    private static final String SIGNED_TEXT = "terminal-1\nA1\ncard-1\n3\n80000\n1798596000";

    KeyPair card;

    @BeforeEach
    void createKeys() throws GeneralSecurityException {
        card = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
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
            long amount, long signedAt, boolean accepted) throws GeneralSecurityException {
        CardPayment payment = new CardPayment(terminal, code, token, merchant, amount);

        assertThat(bankKey().signed(payment, new CardSignature(signedAt, sign(SIGNED_TEXT)))).isEqualTo(accepted);
    }

    @Test
    void refusesTheSignatureOfAnotherCard() throws GeneralSecurityException {
        String signature = sign(SIGNED_TEXT);
        createKeys();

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
        return CardKey.parse(Base64.getEncoder().encodeToString(card.getPublic().getEncoded()));
    }

    private String sign(String text) throws GeneralSecurityException {
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(card.getPrivate());
        signer.update(text.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signer.sign());
    }
}
