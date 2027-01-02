package io.github.baobaoit.baofintech.card;

/** What the card function needs to know about terminals. */
interface Terminals {

    /**
     * Checks that the terminal named in a payment sent it, for its own merchant.
     *
     * @param asked the payment and its signatures
     * @return false for every other sender, without the reason
     */
    boolean sent(SignedPayment asked);
}
