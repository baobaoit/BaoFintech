package io.github.baobaoit.baofintech.ledger;

/** A sender used a code again for a different request, so the first answer does not fit. */
public class CodeAlreadyUsedException extends IllegalArgumentException {

    CodeAlreadyUsedException(TransactionCode code) {
        super("code %s of %s was already used for a different request".formatted(code.value(), code.senderId()));
    }
}
