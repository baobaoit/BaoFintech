package io.github.baobaoit.baofintech.card;

import io.github.baobaoit.baofintech.signature.SignatureKey;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Lets a customer spend the money of one account.
 *
 * @param token names the card
 * @param accountId the ledger account that pays
 * @param locked whether the bank stopped the card, for example because it was stolen
 * @param lastDay the last day on which the card can be used, in Vietnam time
 * @param key checks what the card signed, or null when the card has no key yet
 */
record Card(CardToken token, long accountId, boolean locked, LocalDate lastDay, SignatureKey key) {

    // The server may run in UTC, where a day ends 7 hours later than for the customer.
    private static final ZoneId BANK_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    boolean isUsableAt(Instant now) {
        return !locked && !LocalDate.ofInstant(now, BANK_ZONE).isAfter(lastDay);
    }

    boolean signed(CardPayment payment, CardSignature signature) {
        return key != null && key.signed(payment.textToSign(signature.signedAt()), signature.value());
    }
}
