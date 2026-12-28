package io.github.baobaoit.baofintech.ledger;

/**
 * How much money one request moves. A balance is not an amount, because it can be zero.
 *
 * @param value whole VND, greater than zero
 */
public record Amount(long value) {

    public Amount {
        if (value <= 0) {
            throw new IllegalArgumentException("amount must be greater than zero: " + value);
        }
    }
}
