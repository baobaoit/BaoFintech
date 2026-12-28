package io.github.baobaoit.baofintech.ledger;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only way for other packages to move money and read balances.
 * {@code @Transactional} is on the class, so a new method cannot forget it.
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
     * @param code names this request; the reason and creator may differ when it is sent again
     * @param bankCashId the account for the cash the bank holds
     * @param customerId the account that receives the money
     * @param amount whole VND, greater than zero
     * @param reason why the money moves
     * @param createdBy who or what asked for it
     * @return the id of the transaction that moved the money
     * @throws IllegalArgumentException if an account does not exist or has the wrong type, the amount
     *     is not greater than zero, the reason or creator is blank, or the code was already used with
     *     a different type, account or amount
     */
    public long deposit(
            TransactionCode code, long bankCashId, long customerId, long amount, String reason, String createdBy) {
        Account bankCash = repository.findAccount(bankCashId);
        Account customer = repository.findAccount(customerId);
        LedgerTransaction deposit = LedgerTransaction.deposit(bankCash, customer, amount, reason, createdBy);
        // No account is locked here. Saving the code first makes a repeat wait before it moves any money.
        if (!repository.saveCode(code, ProcessedCode.of(deposit, null))) {
            return repository.findCode(code).filter(first -> first.isFor(deposit))
                    .orElseThrow(() -> alreadyUsed(code)).transactionId();
        }
        long transactionId = repository.save(deposit);
        repository.completeCode(code, transactionId);
        return transactionId;
    }

    /**
     * Moves money from a customer to a merchant, unless the customer holds less than the amount.
     *
     * <p>Sending the same code again returns the first result, even a refusal, and moves no money.
     * Payments from the same customer wait for each other, so together they cannot spend more than
     * the balance.
     *
     * @param code names this request; the reason and creator may differ when it is sent again
     * @param customerId the account that pays
     * @param merchantId the account that receives the money
     * @param amount whole VND, greater than zero
     * @param reason why the money moves
     * @param createdBy who or what asked for it
     * @return accepted with the id of the new transaction, or refused when no money moved
     * @throws IllegalArgumentException if an account does not exist or has the wrong type, the amount
     *     is not greater than zero, the reason or creator is blank, or the code was already used with
     *     a different type, account or amount
     */
    public PaymentResult payment(
            TransactionCode code, long customerId, long merchantId, long amount, String reason, String createdBy) {
        Account customer = repository.lockAccount(customerId);
        Account merchant = repository.findAccount(merchantId);
        LedgerTransaction payment = LedgerTransaction.payment(customer, merchant, amount, reason, createdBy);
        ProcessedCode processed = repository.findCode(code).orElseGet(() -> process(code, payment));
        if (!processed.isFor(payment)) {
            throw alreadyUsed(code);
        }
        return processed.paymentResult();
    }

    private ProcessedCode process(TransactionCode code, LedgerTransaction payment) {
        boolean covered = payment.isCoveredBy(repository.balanceOf(payment.debit()));
        ProcessedCode processed = ProcessedCode.of(payment, covered ? repository.save(payment) : null);
        // A repeat of this payment waits for the customer's lock, so only a different request gets here.
        if (!repository.saveCode(code, processed)) {
            throw alreadyUsed(code);
        }
        return processed;
    }

    private static IllegalArgumentException alreadyUsed(TransactionCode code) {
        return new IllegalArgumentException("code %s of %s was already used for a different request"
                .formatted(code.value(), code.senderId()));
    }

    /**
     * Reads the current balance of an account.
     *
     * @param accountId the account to read
     * @return whole VND
     * @throws IllegalArgumentException if the account does not exist
     */
    public long balanceOf(long accountId) {
        return repository.balanceOf(repository.findAccount(accountId));
    }
}
