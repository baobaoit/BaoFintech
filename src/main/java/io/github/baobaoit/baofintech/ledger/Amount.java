package io.github.baobaoit.baofintech.ledger;

/**
 * How much money one request moves. A balance is not an amount, because it can be zero.
 *
 * @param value whole VND, greater than zero and at most 1,000 billion
 */
public record Amount(long value) {

    // Without a limit, a mistyped amount could make a balance too large to read, so nothing could reverse it.
    private static final long MAX = 1_000_000_000_000L;

    public Amount {
        if (value <= 0) {
            throw new IllegalArgumentException("amount must be greater than zero: " + value);
        }
        if (value > MAX) {
            throw new IllegalArgumentException("amount must be at most " + MAX + ": " + value);
        }
    }
}
