package io.github.baobaoit.baofintech.card;

/** The rule for every name that others send and the database keeps: codes, terminals and card tokens. */
final class Name {

    private Name() {
    }

    // Other text can contain a zero character or be too long for an index. PostgreSQL refuses both, and
    // the sender would get an error of the bank instead of hearing what is wrong.
    static void check(String value, String what) {
        if (value == null || !value.matches("[A-Za-z0-9-]{1,64}")) {
            throw new IllegalArgumentException(what + " is required, with at most 64 letters, digits and dashes");
        }
    }
}
