package io.github.baobaoit.baofintech.card;

/** What the card function needs to know about merchants. */
interface Merchants {

    /**
     * Checks that the merchant named in a collection sent it.
     *
     * @param asked the collection and its signature
     * @return false for every other sender, also for a terminal of this merchant
     */
    boolean sent(SignedCollection asked);
}
