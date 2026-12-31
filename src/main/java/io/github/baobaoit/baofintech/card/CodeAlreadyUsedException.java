package io.github.baobaoit.baofintech.card;

/** A code was sent again with a different payment or collection, so the first answer does not fit. */
class CodeAlreadyUsedException extends IllegalArgumentException {

    CodeAlreadyUsedException(CardPayment payment) {
        super("code %s of %s was already used for a different payment".formatted(payment.code(), payment.terminalId()));
    }

    CodeAlreadyUsedException(CardCollection collection) {
        super("code %s of merchant %d was already used for a different collection"
                .formatted(collection.code(), collection.merchantId()));
    }
}
