package io.github.baobaoit.baofintech.ledger;

/** Stored by name. A new value also needs a migration of {@code ledger_transaction_type_known}. */
public enum TransactionType {
    DEPOSIT,
    PAYMENT
}
