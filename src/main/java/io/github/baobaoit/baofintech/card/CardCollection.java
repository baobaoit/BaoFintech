package io.github.baobaoit.baofintech.card;

/**
 * What a merchant asks when it collects the money of a card payment.
 *
 * @param merchantId the ledger account that receives the money
 * @param code names the collection, unique for this merchant, so that sending it again does not pay again;
 *     at most 64 letters, digits and dashes
 * @param holdId the hold that the payment was answered with
 * @param amount whole VND, at most the held amount
 */
record CardCollection(long merchantId, String code, long holdId, long amount) {

    CardCollection {
        Name.check(code, "code");
    }
}
