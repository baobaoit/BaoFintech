package io.github.baobaoit.baofintech.ledger;

/**
 * A promise of part of a customer's money to one merchant. No money moves yet.
 *
 * @param reason why the money is held
 * @param creator who or what asked for it
 * @param customer the account whose money is held
 * @param merchant the account the money is promised to
 * @param amount how much is held
 */
record Hold(Reason reason, Creator creator, Account customer, Account merchant, Amount amount) {

    /** How long a merchant has to collect the money. */
    static final int DAYS = 7;

    Hold {
        if (customer.type() != Account.Type.CUSTOMER || merchant.type() != Account.Type.MERCHANT) {
            throw new IllegalArgumentException("a hold needs a CUSTOMER and a MERCHANT, not %s and %s"
                    .formatted(customer.type(), merchant.type()));
        }
    }
}
