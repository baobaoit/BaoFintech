package io.github.baobaoit.baofintech.ledger;

import java.util.Optional;

/** What the ledger needs from storage, without saying how it is stored. */
interface LedgerRepository {

    /**
     * Reads one account.
     *
     * @param id the account id
     * @return the account, never null
     * @throws IllegalArgumentException if the account does not exist
     */
    Account findAccount(AccountId id);

    /**
     * Reads one account and locks it until the current database transaction ends. Another caller
     * that locks the same account waits, so read the balance only after this returns.
     *
     * @param id the account id
     * @return the account, never null
     * @throws IllegalArgumentException if the account does not exist
     * @throws IllegalStateException if the database transaction would not see what others saved while
     *     this waited
     */
    Account lockAccount(AccountId id);

    /**
     * Works out the balance from every saved line of the account.
     *
     * @param account an account that exists
     * @return whole VND, zero when the account has no lines
     */
    long balanceOf(Account account);

    /**
     * Adds up the money of the account that is still promised to merchants, without holds that
     * were collected or have ended. Lock the account first, or a new hold can be saved right after
     * this returns.
     *
     * @param account an account that exists
     * @return whole VND, zero when nothing is held
     */
    long heldOf(Account account);

    /**
     * Saves the transaction with its debit and credit lines. The caller must run this in a database
     * transaction, or a failure can leave only some of them saved.
     *
     * @param transaction the money movement to save
     * @return the id given to the saved transaction
     */
    long save(LedgerTransaction transaction);

    /**
     * Saves the hold, which ends {@link Hold#DAYS} days from now.
     *
     * @param hold the promise to save
     * @return the id given to the saved hold
     */
    long save(Hold hold);

    /**
     * Reads one saved transaction with its accounts and amount.
     *
     * @param id the transaction id
     * @return the transaction, never null
     * @throws IllegalArgumentException if the transaction does not exist
     */
    LedgerTransaction findTransaction(long id);

    /**
     * Reads one saved hold. It may already be collected.
     *
     * @param id the hold id
     * @return the hold, never null
     * @throws IllegalArgumentException if the hold does not exist
     */
    Hold findHold(HoldId id);

    /**
     * Tells whether the time of the hold is over, by the clock of the database.
     *
     * @param holdId a hold that exists
     * @return true when the hold no longer keeps its money for the merchant
     */
    boolean hasEnded(long holdId);

    /**
     * Tells whether the money of the hold was collected. Lock the customer's account first, or it can
     * be collected right after this returns.
     *
     * @param holdId the hold that may be closed
     * @return true when a collection of it is saved
     */
    boolean isCollected(long holdId);

    /**
     * Tells whether a reversal of the transaction is saved.
     *
     * @param transactionId the transaction that may have been reversed
     * @return true when its money was already moved back
     */
    boolean isReversed(long transactionId);

    /**
     * Looks up what a code was used for.
     *
     * @param code the code to look for
     * @return empty when the code has no answer yet
     */
    Optional<ProcessedCode> findCode(TransactionCode code);

    /**
     * Remembers the answer to a code, in the same database transaction as the money movement. Waits
     * when another database transaction is saving the same code.
     *
     * @param code the code that was sent
     * @param processed what it asked for and the answer
     * @return false when the code already has an answer, so the caller must undo any money it moved
     */
    boolean saveCode(TransactionCode code, ProcessedCode processed);

    /**
     * Fills in the transaction of a code that was saved before its money moved. The caller must do
     * both in one database transaction, because a code without a transaction means refused.
     *
     * @param code a code that was saved without a transaction
     * @param transactionId the transaction that moved the money
     */
    void completeCode(TransactionCode code, long transactionId);
}
