package io.github.baobaoit.baofintech.ledger;

import org.springframework.stereotype.Service;

@Service
public class LedgerService {

    private final LedgerRepository repository;

    LedgerService(LedgerRepository repository) {
        this.repository = repository;
    }

    /** Returns whole VND. */
    public long balanceOf(long accountId) {
        return repository.balanceOf(repository.findAccount(accountId));
    }
}
