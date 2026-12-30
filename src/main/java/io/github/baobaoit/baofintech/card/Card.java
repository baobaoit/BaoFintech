package io.github.baobaoit.baofintech.card;

import java.time.LocalDate;

/**
 * Lets a customer spend the money of one account.
 *
 * @param token names the card
 * @param accountId the ledger account that pays
 * @param locked whether the bank stopped the card, for example because it was stolen
 * @param lastDay the last day on which the card can be used
 */
record Card(CardToken token, long accountId, boolean locked, LocalDate lastDay) {

    boolean isUsableOn(LocalDate day) {
        return !locked && !day.isAfter(lastDay);
    }
}
