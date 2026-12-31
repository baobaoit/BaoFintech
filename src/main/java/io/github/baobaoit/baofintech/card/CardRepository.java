package io.github.baobaoit.baofintech.card;

import java.util.Optional;

/** What the card function needs from storage. */
interface CardRepository {

    /**
     * Finds one card and locks it until the current database transaction ends. Another payment or
     * change of the same card waits, so look for an earlier answer only after this returns.
     *
     * @param token names the card
     * @return the card, or empty when no card has this token
     */
    Optional<Card> lock(CardToken token);

    /**
     * Finds the first answer given to the terminal and code of a payment.
     *
     * @param payment names the terminal and code; the saved payment may differ in everything else
     * @return the saved payment with its answer, or empty when the code is new
     */
    Optional<AnsweredPayment> findAnswer(CardPayment payment);

    /**
     * Saves an answer, unless the terminal already used the code.
     *
     * @param answered the payment and its answer
     * @return false when the code was already used and nothing was saved
     */
    boolean save(AnsweredPayment answered);
}
