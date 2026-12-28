package io.github.baobaoit.baofintech.ledger;

/**
 * One movement of money. It has a single amount, so the debit and the credit cannot differ.
 *
 * @param type what kind of movement this is, which fixes the account types on each side
 * @param reason why the money moves, not blank
 * @param createdBy who or what asked for it, not blank
 * @param debit the account on the debit side
 * @param credit the account on the credit side, different from the debit side
 * @param amount whole VND, greater than zero
 */
record LedgerTransaction(
        Type type,
        String reason,
        String createdBy,
        Account debit,
        Account credit,
        long amount) {

    /** Stored by name. A new value also needs a migration of {@code ledger_transaction_type_known}. */
    enum Type {
        DEPOSIT(Account.Type.BANK_CASH, Account.Type.CUSTOMER),
        PAYMENT(Account.Type.CUSTOMER, Account.Type.MERCHANT);

        private final Account.Type debit;
        private final Account.Type credit;

        Type(Account.Type debit, Account.Type credit) {
            this.debit = debit;
            this.credit = credit;
        }
    }

    LedgerTransaction {
        requireText(reason, "reason");
        requireText(createdBy, "createdBy");
        if (debit.id() == credit.id()) {
            throw new IllegalArgumentException("debit and credit use the same account: " + debit.id());
        }
        if (debit.type() != type.debit || credit.type() != type.credit) {
            throw new IllegalArgumentException("%s must debit %s and credit %s, not debit %s and credit %s"
                    .formatted(type, type.debit, type.credit, debit.type(), credit.type()));
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be greater than zero: " + amount);
        }
    }

    static LedgerTransaction deposit(
            Account bankCash, Account customer, long amount, String reason, String createdBy) {
        return new LedgerTransaction(Type.DEPOSIT, reason, createdBy, bankCash, customer, amount);
    }

    static LedgerTransaction payment(
            Account customer, Account merchant, long amount, String reason, String createdBy) {
        return new LedgerTransaction(Type.PAYMENT, reason, createdBy, customer, merchant, amount);
    }

    /**
     * Tells whether the debited account holds enough money for this transaction.
     *
     * @param debitBalance the balance of the debited account before this transaction, in whole VND
     * @return true when the balance is at least the amount
     */
    boolean isCoveredBy(long debitBalance) {
        return debitBalance >= amount;
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
    }
}
