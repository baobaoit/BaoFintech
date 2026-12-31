package io.github.baobaoit.baofintech.card;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.util.Base64;

/** A card that can sign. Its keys are made when a test runs. */
record TestCard(KeyPair keys) {

    static TestCard create() throws GeneralSecurityException {
        return new TestCard(KeyPairGenerator.getInstance("Ed25519").generateKeyPair());
    }

    String publicKey() {
        return Base64.getEncoder().encodeToString(keys.getPublic().getEncoded());
    }

    CardSignature sign(CardPayment payment) {
        return sign(payment, 0);
    }

    CardSignature sign(CardPayment payment, int secondsAgo) {
        long signedAt = Instant.now().getEpochSecond() - secondsAgo;
        return new CardSignature(signedAt, sign(payment.textToSign(signedAt)));
    }

    String sign(String text) {
        try {
            Signature signer = Signature.getInstance("Ed25519");
            signer.initSign(keys.getPrivate());
            signer.update(text.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signer.sign());
        } catch (GeneralSecurityException broken) {
            throw new IllegalStateException(broken);
        }
    }
}
