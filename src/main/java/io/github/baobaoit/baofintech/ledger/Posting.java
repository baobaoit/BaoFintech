package io.github.baobaoit.baofintech.ledger;

/**
 * One movement of money. It has a single amount, so the debit and the credit cannot differ.
 *
 * @param amount whole VND, greater than zero
 */
public record Posting(
        TransactionType type,
        String reason,
        String createdBy,
        long debitAccountId,
        long creditAccountId,
        long amount) {
}
