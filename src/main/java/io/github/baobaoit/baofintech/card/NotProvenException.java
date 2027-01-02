package io.github.baobaoit.baofintech.card;

/** The terminal is not proven. Gives no reason, so that nobody can find out which terminals exist. */
class NotProvenException extends RuntimeException {

    NotProvenException() {
        super("terminal is unknown, of another merchant, or did not sign this");
    }
}
