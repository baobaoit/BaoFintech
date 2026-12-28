package io.github.baobaoit.baofintech.ledger;

/** What the ledger needs from storage, without saying how it is stored. */
interface LedgerRepository {

    /** @throws IllegalArgumentException if the account does not exist */
    Account findAccount(long id);

    long balanceOf(Account account);

    /** Returns the id of the saved transaction. */
    long save(LedgerTransaction transaction);
}
