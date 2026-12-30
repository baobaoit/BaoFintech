package io.github.baobaoit.baofintech.card;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.SignatureException;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Checks what a card signed. It cannot sign, so reading the bank's database is not enough to pay.
 *
 * @param value the Ed25519 public key of the card
 */
record CardKey(PublicKey value) {

    private static final String ALGORITHM = "Ed25519";

    /**
     * Reads a saved key.
     *
     * @param base64 the key in X.509 form, as Base64
     * @return the key
     * @throws IllegalStateException if this is no Ed25519 key, which is a mistake of the bank and not of the terminal
     */
    static CardKey parse(String base64) {
        try {
            X509EncodedKeySpec key = new X509EncodedKeySpec(Base64.getDecoder().decode(base64));
            return new CardKey(KeyFactory.getInstance(ALGORITHM).generatePublic(key));
        } catch (IllegalArgumentException | GeneralSecurityException broken) {
            throw new IllegalStateException("the saved card key is broken", broken);
        }
    }

    boolean signed(CardPayment payment, CardSignature signature) {
        try {
            Signature check = Signature.getInstance(ALGORITHM);
            check.initVerify(value);
            check.update(payment.textToSign(signature.signedAt()).getBytes(StandardCharsets.UTF_8));
            return check.verify(Base64.getDecoder().decode(signature.value()));
        } catch (IllegalArgumentException | SignatureException noSignature) {
            return false;
        } catch (GeneralSecurityException broken) {
            throw new IllegalStateException("the card key cannot be used", broken);
        }
    }
}
