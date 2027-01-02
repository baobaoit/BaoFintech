package io.github.baobaoit.baofintech.card;

/** The sender is not proven. Gives no single reason, so that nobody can find out which senders exist. */
class NotProvenException extends RuntimeException {

    private final String missing;

    NotProvenException(String missing, String message) {
        super(message);
        this.missing = missing;
    }

    String missing() {
        return missing;
    }
}
