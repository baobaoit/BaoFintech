package io.github.baobaoit.baofintech.ledger;

/** The rule shared by every value that is written down as text. */
final class RequiredText {

    private RequiredText() {
    }

    static void check(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
    }
}
