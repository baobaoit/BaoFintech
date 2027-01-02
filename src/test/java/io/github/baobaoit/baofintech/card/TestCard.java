package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.signature.TestSigner;
import java.time.Instant;

/** A card that can sign. */
record TestCard(TestSigner signer) {

    static TestCard create() {
        return new TestCard(TestSigner.create());
    }

    String publicKey() {
        return signer.publicKey();
    }

    CardSignature sign(CardPayment payment) {
        return sign(payment, 0);
    }

    CardSignature sign(CardPayment payment, int secondsAgo) {
        long signedAt = Instant.now().getEpochSecond() - secondsAgo;
        return new CardSignature(signedAt, sign(payment.textToSign(signedAt)));
    }

    String sign(String text) {
        return signer.sign(text);
    }
}
