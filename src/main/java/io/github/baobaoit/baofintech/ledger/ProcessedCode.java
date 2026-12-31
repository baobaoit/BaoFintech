package io.github.baobaoit.baofintech.ledger;

/**
 * What a code asked for and the answer it got.
 *
 * @param type the name of a {@link LedgerTransaction.Type}, or HOLD, which moves no money
 * @param debitAccountId the account on the debit side
 * @param creditAccountId the account on the credit side
 * @param amount whole VND
 * @param reversedId the transaction to reverse, or null when it was no reversal
 * @param transactionId the transaction that moved the money, or null when it was refused or a hold
 * @param holdId the new hold, or the hold to collect; null when a hold was refused and for other types
 */
record ProcessedCode(
        String type, long debitAccountId, long creditAccountId, long amount, Long reversedId,
        Long transactionId, Long holdId) {

    static ProcessedCode of(LedgerTransaction asked, Long transactionId) {
        return new ProcessedCode(
                asked.type().name(), asked.debit().id().value(), asked.credit().id().value(), asked.amount().value(),
                asked.reversedId(), transactionId, asked.collectedHoldId());
    }

    static ProcessedCode of(Hold asked, Long holdId) {
        return new ProcessedCode("HOLD", asked.customer().id().value(), asked.merchant().id().value(),
                asked.amount().value(), null, null, holdId);
    }

    boolean isFor(LedgerTransaction asked) {
        return equals(of(asked, transactionId));
    }

    boolean isFor(Hold asked) {
        return equals(of(asked, holdId));
    }

    TransactionResult result() {
        return transactionId == null ? new TransactionResult.Refused() : new TransactionResult.Accepted(transactionId);
    }

    HoldResult holdResult() {
        return holdId == null ? new HoldResult.Refused() : new HoldResult.Accepted(new HoldId(holdId));
    }
}
