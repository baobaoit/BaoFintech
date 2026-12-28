package io.github.baobaoit.baofintech.ledger;

/**
 * One movement of money. It has a single amount, so the debit and the credit cannot differ.
 *
 * @param amount whole VND
 */
public record LedgerTransaction(
        Type type,
        String reason,
        String createdBy,
        long debitAccountId,
        long creditAccountId,
        long amount) {

    /** Stored by name. A new value also needs a migration of {@code ledger_transaction_type_known}. */
    public enum Type {
        DEPOSIT,
        PAYMENT
    }

    public LedgerTransaction {
        requireText(reason, "reason");
        requireText(createdBy, "createdBy");
        if (debitAccountId == creditAccountId) {
            throw new IllegalArgumentException("debit and credit use the same account: " + debitAccountId);
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be greater than zero: " + amount);
        }
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
    }
}
