package io.github.baobaoit.baofintech.card;

/** The terminal sent a code again with a different payment, so the first answer does not fit. */
class CodeAlreadyUsedException extends IllegalArgumentException {

    CodeAlreadyUsedException(CardPayment payment) {
        super("code %s of %s was already used for a different payment".formatted(payment.code(), payment.terminalId()));
    }
}
