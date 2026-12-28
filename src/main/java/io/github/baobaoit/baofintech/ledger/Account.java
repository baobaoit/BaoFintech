package io.github.baobaoit.baofintech.ledger;

public record Account(long id, Type type) {

    public enum Type {
        CUSTOMER,
        MERCHANT,
        BANK_CASH
    }

    public long balance(long totalDebits, long totalCredits) {
        return totalDebits - totalCredits;
    }
}
