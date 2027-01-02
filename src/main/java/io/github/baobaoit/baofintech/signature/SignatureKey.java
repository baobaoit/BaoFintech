package io.github.baobaoit.baofintech.signature;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.SignatureException;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Checks what somebody signed. It cannot sign, so reading the bank's database is not enough to send requests.
 *
 * @param value an Ed25519 public key
 */
public record SignatureKey(PublicKey value) {

    private static final String ALGORITHM = "Ed25519";

    /**
     * Reads a saved key.
     *
     * @param base64 the key in X.509 form, as Base64
     * @return the key
     * @throws IllegalStateException if this is no Ed25519 key, which is a mistake of the bank and not of the sender
     */
    public static SignatureKey parse(String base64) {
        try {
            X509EncodedKeySpec key = new X509EncodedKeySpec(Base64.getDecoder().decode(base64));
            return new SignatureKey(KeyFactory.getInstance(ALGORITHM).generatePublic(key));
        } catch (IllegalArgumentException | GeneralSecurityException broken) {
            throw new IllegalStateException("the saved key is broken", broken);
        }
    }

    /**
     * Checks a signature.
     *
     * @param text what should have been signed
     * @param signature the signature as Base64
     * @return false when the signature belongs to another text or key, or is no signature at all
     */
    public boolean signed(String text, String signature) {
        try {
            Signature check = Signature.getInstance(ALGORITHM);
            check.initVerify(value);
            check.update(text.getBytes(StandardCharsets.UTF_8));
            return check.verify(Base64.getDecoder().decode(signature));
        } catch (IllegalArgumentException | SignatureException noSignature) {
            return false;
        } catch (GeneralSecurityException broken) {
            throw new IllegalStateException("the key cannot be used", broken);
        }
    }
}
