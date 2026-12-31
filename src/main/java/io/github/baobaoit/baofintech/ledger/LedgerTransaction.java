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
 * @param collectedHoldId the hold that this one collects and closes, or null when it collects none
 */
record LedgerTransaction(
        Type type,
        Reason reason,
        Creator creator,
        Account debit,
        Account credit,
        Amount amount,
        Long reversedId,
        Long collectedHoldId) {

    /** Stored by name. A new value also needs a migration of {@code ledger_transaction_type_known}. */
    enum Type {
        DEPOSIT(Account.Type.BANK_CASH, Account.Type.CUSTOMER),
        PAYMENT(Account.Type.CUSTOMER, Account.Type.MERCHANT),
        COLLECTION(Account.Type.CUSTOMER, Account.Type.MERCHANT),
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
        if ((type == Type.COLLECTION) != (collectedHoldId != null)) {
            throw new IllegalArgumentException("%s cannot have collected hold %s".formatted(type, collectedHoldId));
        }
    }

    static LedgerTransaction deposit(RequestInfo request, Account bankCash, Account customer, Amount amount) {
        return new LedgerTransaction(
                Type.DEPOSIT, request.reason(), request.creator(), bankCash, customer, amount, null, null);
    }

    static LedgerTransaction payment(RequestInfo request, Account customer, Account merchant, Amount amount) {
        return new LedgerTransaction(
                Type.PAYMENT, request.reason(), request.creator(), customer, merchant, amount, null, null);
    }

    /**
     * Moves held money to the merchant.
     *
     * @param request why it moves, and who or what asked for that
     * @param holdId the id of the hold
     * @param hold the hold, which gives the accounts
     * @param merchantId who asks for the money
     * @param amount how much moves, at most the held amount
     * @return the money movement, which also closes the hold
     * @throws IllegalArgumentException if the hold is for another merchant or for less money
     */
    static LedgerTransaction collection(
            RequestInfo request, HoldId holdId, Hold hold, AccountId merchantId, Amount amount) {
        if (!hold.merchant().id().equals(merchantId)) {
            throw holdId.unknown();
        }
        if (amount.value() > hold.amount().value()) {
            throw new IllegalArgumentException("cannot collect %d from a hold of %d"
                    .formatted(amount.value(), hold.amount().value()));
        }
        return new LedgerTransaction(Type.COLLECTION, request.reason(), request.creator(),
                hold.customer(), hold.merchant(), amount, null, holdId.value());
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
                reversed.credit(), reversed.debit(), reversed.amount(), reversedId, null);
    }
}
