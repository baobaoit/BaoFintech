package io.github.baobaoit.baofintech.ledger;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Balances are not checked yet, and calling a method twice moves the money twice.
 *
 * <p>{@code @Transactional} is on the class, so a new method cannot forget it.
 */
@Service
@Transactional
public class LedgerService {

    private final LedgerRepository repository;

    LedgerService(LedgerRepository repository) {
        this.repository = repository;
    }

    public long deposit(long bankCashId, long customerId, long amount, String reason, String createdBy) {
        Account bankCash = repository.findAccount(bankCashId);
        Account customer = repository.findAccount(customerId);
        return repository.save(LedgerTransaction.deposit(bankCash, customer, amount, reason, createdBy));
    }

    public long payment(long customerId, long merchantId, long amount, String reason, String createdBy) {
        Account customer = repository.findAccount(customerId);
        Account merchant = repository.findAccount(merchantId);
        return repository.save(LedgerTransaction.payment(customer, merchant, amount, reason, createdBy));
    }

    /** Returns whole VND. */
    public long balanceOf(long accountId) {
        return repository.balanceOf(repository.findAccount(accountId));
    }
}
