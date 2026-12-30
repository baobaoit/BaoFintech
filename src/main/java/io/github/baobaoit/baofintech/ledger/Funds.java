package io.github.baobaoit.baofintech.ledger;

/**
 * The money of one account, and how much of it is already promised to merchants.
 *
 * @param balance the ledger balance, in whole VND
 * @param held the part of the balance that is held, in whole VND
 */
record Funds(long balance, long held) {

    /**
     * Tells whether the money that is not held is enough.
     *
     * @param amount how much is about to be spent
     * @return true when at least the amount is available
     */
    boolean cover(Amount amount) {
        return balance - held >= amount.value();
    }
}
