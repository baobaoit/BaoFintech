package io.github.baobaoit.baofintech.ledger;

/**
 * An account that money moves into or out of.
 *
 * @param id the id given by storage
 * @param type whose money the account tracks, which decides how its balance is worked out
 */
record Account(AccountId id, Type type) {

    enum Type {
        CUSTOMER,
        MERCHANT,
        BANK_CASH
    }

    /**
     * Works out the balance. Money in is a credit for customers and merchants, because the bank owes
     * it to them. Money in is a debit for the bank's own cash.
     *
     * @param totalDebits the sum of all debit lines, in whole VND
     * @param totalCredits the sum of all credit lines, in whole VND
     * @return whole VND, negative when more money went out than came in
     */
    long balance(long totalDebits, long totalCredits) {
        return switch (type) {
            case BANK_CASH -> totalDebits - totalCredits;
            case CUSTOMER, MERCHANT -> totalCredits - totalDebits;
        };
    }
}
