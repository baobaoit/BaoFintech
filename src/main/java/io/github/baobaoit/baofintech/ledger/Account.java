package io.github.baobaoit.baofintech.ledger;

record Account(long id, Type type) {

    enum Type {
        CUSTOMER,
        MERCHANT,
        BANK_CASH
    }

    long balance(long totalDebits, long totalCredits) {
        return switch (type) {
            case BANK_CASH -> totalDebits - totalCredits;
            case CUSTOMER, MERCHANT -> totalCredits - totalDebits;
        };
    }
}
