package io.github.baobaoit.baofintech.card;

/**
 * Names one card without being its card number, which this project must never see.
 *
 * @param value the token, not blank, and not 12 or more digits, spaces and dashes only
 */
public record CardToken(String value) {

    public CardToken {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("card token is required");
        }
        // The message leaves the value out, because it would end up in logs.
        if (value.matches("[0-9 -]{12,}")) {
            throw new IllegalArgumentException("card token must not look like a card number");
        }
    }
}
