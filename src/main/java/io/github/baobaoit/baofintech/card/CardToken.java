package io.github.baobaoit.baofintech.card;

/**
 * Names one card without being its card number, which this project must never see.
 *
 * @param value the token, at most 64 letters, digits and dashes, and not 12 or more digits and dashes only
 */
public record CardToken(String value) {

    public CardToken {
        // The message leaves the value out, because it would end up in logs.
        if (value != null && value.matches("[0-9 -]{12,}")) {
            throw new IllegalArgumentException("card token must not look like a card number");
        }
        Name.check(value, "card token");
    }
}
