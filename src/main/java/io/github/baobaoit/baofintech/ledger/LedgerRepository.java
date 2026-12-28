package io.github.baobaoit.baofintech.ledger;

/** What the ledger needs from storage, without saying how it is stored. */
interface LedgerRepository {

    /**
     * Reads one account.
     *
     * @param id the account id
     * @return the account, never null
     * @throws IllegalArgumentException if the account does not exist
     */
    Account findAccount(long id);

    /**
     * Reads one account and locks it until the current database transaction ends. Another caller
     * that locks the same account waits, so read the balance only after this returns.
     *
     * @param id the account id
     * @return the account, never null
     * @throws IllegalArgumentException if the account does not exist
     */
    Account lockAccount(long id);

    /**
     * Works out the balance from every saved line of the account.
     *
     * @param account an account that exists
     * @return whole VND, zero when the account has no lines
     */
    long balanceOf(Account account);

    /**
     * Saves the transaction with its debit and credit lines. The caller must run this in a database
     * transaction, or a failure can leave only some of them saved.
     *
     * @param transaction the money movement to save
     * @return the id given to the saved transaction
     */
    long save(LedgerTransaction transaction);
}
