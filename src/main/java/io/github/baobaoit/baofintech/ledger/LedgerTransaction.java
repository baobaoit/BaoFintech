package io.github.baobaoit.baofintech.ledger;

/**
 * One movement of money. It has a single amount, so the debit and the credit cannot differ.
 *
 * @param type what kind of movement this is, which fixes the account types on each side
 * @param reason why the money moves
 * @param creator who or what asked for it
 * @param debit the account on the debit side
 * @param credit the account on the credit side, different from the debit side
 * @param amount how much moves
 * @param reversedId the transaction that this one reverses, or null when it reverses none
 */
record LedgerTransaction(
        Type type,
        Reason reason,
        Creator creator,
        Account debit,
        Account credit,
        Amount amount,
        Long reversedId) {

    /** Stored by name. A new value also needs a migration of {@code ledger_transaction_type_known}. */
    enum Type {
        DEPOSIT(Account.Type.BANK_CASH, Account.Type.CUSTOMER),
        PAYMENT(Account.Type.CUSTOMER, Account.Type.MERCHANT),
        /** Has no sides of its own, because it swaps the sides of the transaction it reverses. */
        REVERSAL(null, null);

        private final Account.Type debit;
        private final Account.Type credit;

        Type(Account.Type debit, Account.Type credit) {
            this.debit = debit;
            this.credit = credit;
        }
    }

    LedgerTransaction {
        if (debit.id().equals(credit.id())) {
            throw new IllegalArgumentException("debit and credit use the same account: " + debit.id().value());
        }
        if (type != Type.REVERSAL && (debit.type() != type.debit || credit.type() != type.credit)) {
            throw new IllegalArgumentException("%s must debit %s and credit %s, not debit %s and credit %s"
                    .formatted(type, type.debit, type.credit, debit.type(), credit.type()));
        }
        if ((type == Type.REVERSAL) != (reversedId != null)) {
            throw new IllegalArgumentException("%s cannot have reversed transaction %s".formatted(type, reversedId));
        }
    }

    static LedgerTransaction deposit(RequestInfo request, Account bankCash, Account customer, Amount amount) {
        return new LedgerTransaction(
                Type.DEPOSIT, request.reason(), request.creator(), bankCash, customer, amount, null);
    }

    static LedgerTransaction payment(RequestInfo request, Account customer, Account merchant, Amount amount) {
        return new LedgerTransaction(
                Type.PAYMENT, request.reason(), request.creator(), customer, merchant, amount, null);
    }

    /**
     * Moves the money of an earlier transaction back.
     *
     * @param request why it has to be reversed, and who or what asked for that
     * @param reversedId the id of the earlier transaction
     * @param reversed the earlier transaction, which gives the accounts and the amount
     * @return the same amount in the opposite direction
     * @throws IllegalArgumentException if the earlier transaction is a reversal itself
     */
    static LedgerTransaction reversal(RequestInfo request, long reversedId, LedgerTransaction reversed) {
        if (reversed.type() == Type.REVERSAL) {
            throw new IllegalArgumentException("a reversal cannot be reversed: " + reversedId);
        }
        return new LedgerTransaction(Type.REVERSAL, request.reason(), request.creator(),
                reversed.credit(), reversed.debit(), reversed.amount(), reversedId);
    }

    /**
     * Tells whether the debited account holds enough money for this transaction.
     *
     * @param debitBalance the balance of the debited account before this transaction, in whole VND
     * @return true when the balance is at least the amount
     */
    boolean isCoveredBy(long debitBalance) {
        return debitBalance >= amount.value();
    }
}
