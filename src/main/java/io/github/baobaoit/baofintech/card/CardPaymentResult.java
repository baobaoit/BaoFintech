package io.github.baobaoit.baofintech.card;

/** The answer to a card payment. A refusal is a normal answer, so it is a result and not an exception. */
sealed interface CardPaymentResult {

    /**
     * The money is held for the merchant.
     *
     * @param holdId what the merchant needs to collect the money
     */
    record Accepted(long holdId) implements CardPaymentResult {
    }

    /**
     * Nothing is held.
     *
     * @param reason why the bank refused
     */
    record Refused(Reason reason) implements CardPaymentResult {

        enum Reason { TERMINAL_BLOCKED, CARD_NOT_USABLE, SIGNATURE_NOT_RECENT, NOT_ENOUGH_MONEY }
    }
}
