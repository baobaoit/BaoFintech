package io.github.baobaoit.baofintech.card;

/**
 * A payment and the answer it got, kept so that sending it again gets the same answer.
 *
 * @param payment what was asked
 * @param result the first answer
 */
record AnsweredPayment(CardPayment payment, CardPaymentResult result) {
}
