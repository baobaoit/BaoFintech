package io.github.baobaoit.baofintech.ledger;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only way for other packages to move money and read balances.
 * {@code @Transactional} is on the class, so a new method cannot forget it.
 *
 * <p>A caller may already have a database transaction open. Payments and reversals then need it to use
 * READ COMMITTED, the default, because the ledger joins it and cannot change its level.
 */
@Service
@Transactional
public class LedgerService {

    private final LedgerRepository repository;

    LedgerService(LedgerRepository repository) {
        this.repository = repository;
    }

    /**
     * Puts money into a customer's account, against the cash the bank received.
     *
     * <p>Sending the same code again returns the first result and moves no money. A deposit does not
     * wait for payments of the same customer.
     *
     * @param request the code, reason and creator
     * @param bankCashId the account for the cash the bank holds
     * @param customerId the account that receives the money
     * @param amount how much moves
     * @return the id of the transaction that moved the money
     * @throws IllegalArgumentException if an account does not exist or has the wrong type, or the code
     *     was already used with a different type, account or amount
     */
    public long deposit(RequestInfo request, AccountId bankCashId, AccountId customerId, Amount amount) {
        TransactionCode code = request.code();
        Account bankCash = repository.findAccount(bankCashId);
        Account customer = repository.findAccount(customerId);
        LedgerTransaction deposit = LedgerTransaction.deposit(request, bankCash, customer, amount);
        // No account is locked here. Saving the code first makes a repeat wait before it moves any money.
        if (!repository.saveCode(code, ProcessedCode.of(deposit, null))) {
            return repository.findCode(code).filter(first -> first.isFor(deposit))
                    .orElseThrow(() -> new CodeAlreadyUsedException(code)).transactionId();
        }
        long transactionId = repository.save(deposit);
        repository.completeCode(code, transactionId);
        return transactionId;
    }

    /**
     * Moves money from a customer to a merchant, unless less than the amount is available. Held
     * money is not available.
     *
     * <p>Sending the same code again returns the first result, even a refusal, and moves no money.
     * Payments from the same customer wait for each other, so together they cannot spend more than
     * is available.
     *
     * @param request the code, reason and creator
     * @param customerId the account that pays
     * @param merchantId the account that receives the money
     * @param amount how much moves
     * @return accepted with the id of the new transaction, or refused when no money moved
     * @throws IllegalArgumentException if an account does not exist or has the wrong type, or the code
     *     was already used with a different type, account or amount
     * @throws IllegalStateException if the caller's database transaction does not use READ COMMITTED
     */
    public TransactionResult payment(RequestInfo request, AccountId customerId, AccountId merchantId, Amount amount) {
        Account customer = repository.lockAccount(customerId);
        Account merchant = repository.findAccount(merchantId);
        LedgerTransaction payment = LedgerTransaction.payment(request, customer, merchant, amount);
        return processOnce(request.code(), payment);
    }

    /**
     * Moves the money of an earlier transaction back, unless the account that received it has less than
     * the amount available by now.
     *
     * <p>Sending the same code again returns the first result, even a refusal, and moves no money.
     * Reversals of one transaction wait for each other, so only one of them moves the money.
     *
     * @param request the code, reason and creator
     * @param transactionId the transaction to reverse
     * @return accepted with the id of the new transaction, or refused when no money moved
     * @throws IllegalArgumentException if the transaction does not exist, is already reversed or is a
     *     reversal itself, or the code was already used for a different request
     * @throws IllegalStateException if the caller's database transaction does not use READ COMMITTED
     */
    public TransactionResult reverse(RequestInfo request, long transactionId) {
        LedgerTransaction reversed = repository.findTransaction(transactionId);
        LedgerTransaction reversal = LedgerTransaction.reversal(request, transactionId, reversed);
        repository.lockAccount(reversal.debit().id());
        return processOnce(request.code(), reversal);
    }

    /**
     * Promises part of a customer's money to a merchant, unless less than the amount is available. The
     * balance stays the same, but nothing else can spend the held money.
     *
     * <p>Sending the same code again returns the first result, even a refusal, and holds no more money.
     * Holds and payments of the same customer wait for each other.
     *
     * @param request the code, reason and creator
     * @param customerId the account whose money is held
     * @param merchantId the account the money is promised to
     * @param amount how much is held
     * @return accepted with the id of the new hold, or refused when nothing is held
     * @throws IllegalArgumentException if an account does not exist or has the wrong type, or the code
     *     was already used for a different request
     * @throws IllegalStateException if the caller's database transaction does not use READ COMMITTED
     */
    public HoldResult hold(RequestInfo request, AccountId customerId, AccountId merchantId, Amount amount) {
        TransactionCode code = request.code();
        Account customer = repository.lockAccount(customerId);
        Hold asked = new Hold(
                request.reason(), request.creator(), customer, repository.findAccount(merchantId), amount);
        ProcessedCode processed = repository.findCode(code).orElseGet(() -> saveCode(
                code, ProcessedCode.of(asked, fundsOf(customer).cover(amount) ? repository.save(asked) : null)));
        if (!processed.isFor(asked)) {
            throw new CodeAlreadyUsedException(code);
        }
        return processed.holdResult();
    }

    /**
     * Moves held money to the merchant and closes the hold. What is not collected becomes available to
     * the customer again. After the hold has ended, the merchant is paid only if the whole amount is
     * still available.
     *
     * <p>Sending the same code again returns the first result, even a refusal, and moves no money. Collections of one
     * hold wait for each other, so only one of them moves the money.
     *
     * @param request the code, reason and creator
     * @param holdId the hold to collect
     * @param merchantId the merchant that asks, who must be the one the money is promised to
     * @param amount how much moves, at most the held amount
     * @return accepted with the id of the new transaction, or refused when the hold has ended and too little
     *     is available
     * @throws IllegalArgumentException if this merchant has no such hold, it holds less than the amount or
     *     was already collected, or the code was already used for a different request
     * @throws IllegalStateException if the caller's database transaction does not use READ COMMITTED
     */
    public TransactionResult collect(RequestInfo request, HoldId holdId, AccountId merchantId, Amount amount) {
        LedgerTransaction collection =
                LedgerTransaction.collection(request, holdId, repository.findHold(holdId), merchantId, amount);
        repository.lockAccount(collection.debit().id());
        return processOnce(request.code(), collection);
    }

    // The caller must hold the lock of the debited account.
    private TransactionResult processOnce(TransactionCode code, LedgerTransaction asked) {
        ProcessedCode processed = repository.findCode(code).orElseGet(() -> process(code, asked));
        if (!processed.isFor(asked)) {
            throw new CodeAlreadyUsedException(code);
        }
        return processed.result();
    }

    private ProcessedCode process(TransactionCode code, LedgerTransaction asked) {
        if (asked.reversedId() != null && repository.isReversed(asked.reversedId())) {
            throw new IllegalArgumentException("transaction " + asked.reversedId() + " was already reversed");
        }
        if (asked.collectedHoldId() != null && repository.isCollected(asked.collectedHoldId())) {
            throw new IllegalArgumentException("hold " + asked.collectedHoldId() + " was already collected");
        }
        // The available balance leaves out held money, but that is what a collection in time spends.
        boolean held = asked.collectedHoldId() != null && !repository.hasEnded(asked.collectedHoldId());
        boolean covered = held || fundsOf(asked.debit()).cover(asked.amount());
        return saveCode(code, ProcessedCode.of(asked, covered ? repository.save(asked) : null));
    }

    private Funds fundsOf(Account account) {
        return new Funds(repository.balanceOf(account), repository.heldOf(account));
    }

    private ProcessedCode saveCode(TransactionCode code, ProcessedCode processed) {
        // A repeat waits for the lock of the account, so only a different request finds the code taken.
        if (!repository.saveCode(code, processed)) {
            throw new CodeAlreadyUsedException(code);
        }
        return processed;
    }

    /**
     * Reads the ledger balance of an account, which still includes the money that is held.
     *
     * @param accountId the account to read
     * @return whole VND
     * @throws IllegalArgumentException if the account does not exist
     */
    public long balanceOf(AccountId accountId) {
        return repository.balanceOf(repository.findAccount(accountId));
    }
}
