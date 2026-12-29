package io.github.baobaoit.baofintech.ledger;

/**
 * What a code asked for and the answer it got.
 *
 * @param type what kind of movement was asked for
 * @param debitAccountId the account on the debit side
 * @param creditAccountId the account on the credit side
 * @param amount whole VND
 * @param reversedId the transaction to reverse, or null when it was no reversal
 * @param transactionId the transaction that moved the money, or null when it was refused
 */
record ProcessedCode(
        LedgerTransaction.Type type, long debitAccountId, long creditAccountId, long amount, Long reversedId,
        Long transactionId) {

    static ProcessedCode of(LedgerTransaction asked, Long transactionId) {
        return new ProcessedCode(
                asked.type(), asked.debit().id().value(), asked.credit().id().value(), asked.amount().value(),
                asked.reversedId(), transactionId);
    }

    boolean isFor(LedgerTransaction asked) {
        return equals(of(asked, transactionId));
    }

    TransactionResult result() {
        return transactionId == null ? new TransactionResult.Refused() : new TransactionResult.Accepted(transactionId);
    }
}
