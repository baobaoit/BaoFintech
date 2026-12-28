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
        Account debit,
        Account credit,
        long amount) {

    /** Stored by name. A new value also needs a migration of {@code ledger_transaction_type_known}. */
    public enum Type {
        DEPOSIT,
        PAYMENT
    }

    public LedgerTransaction {
        requireText(reason, "reason");
        requireText(createdBy, "createdBy");
        if (debit.id() == credit.id()) {
            throw new IllegalArgumentException("debit and credit use the same account: " + debit.id());
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be greater than zero: " + amount);
        }
    }

    public static LedgerTransaction deposit(
            Account bankCash, Account customer, long amount, String reason, String createdBy) {
        return new LedgerTransaction(Type.DEPOSIT, reason, createdBy, bankCash, customer, amount);
    }

    public static LedgerTransaction payment(
            Account customer, Account merchant, long amount, String reason, String createdBy) {
        return new LedgerTransaction(Type.PAYMENT, reason, createdBy, customer, merchant, amount);
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
    }
}
