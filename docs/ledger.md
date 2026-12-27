# Ledger design

The ledger records every movement of money and answers how much each account
holds. It comes first because card payments need a balance to check.

Read this file before working on the ledger. Update it in the pull request that
changes a decision or finishes a slice.

## Problem

Assume an application that keeps one `balance` column per account: it reads the
balance, calculates, and writes the result back.

| Situation | Harm |
|---|---|
| A customer asks why the balance changed | Nobody can explain it, and the bank has no evidence |
| Two payments of 80,000 arrive together on a balance of 100,000 | Both succeed, one debit is lost, and the bank loses 80,000 |
| The response is lost and the terminal sends the same payment again | The customer pays twice |
| The server stops after the debit and before the credit | The customer loses money that the merchant never receives |

## Requirements

1. Every balance change can be explained by recorded money movements.
2. No debit is lost when transactions run at the same time, and an account never
   spends more than it holds.
3. Each terminal id and transaction code pair moves money at most once.
   - Same code, same content: return the first result, including a refusal.
   - Same code, different content: reject and move no money.

## Rules

- A transaction has one debit line and one credit line of the same amount. Both
  are written, or neither is.
- Lines are only added, never changed or deleted. A mistake is corrected by a
  reversal, which is a new transaction in the opposite direction, followed by
  the correct transaction.
- Customer and merchant balances never go below zero. A transaction without
  enough money is refused and writes no lines.
- The sender creates the transaction code before the first attempt and reuses it
  for every retry. A code created by the ledger would not work: when the
  response is lost, the sender never learns it.

Customer and merchant accounts are money the bank owes, so a debit lowers them
and a credit raises them. The bank's cash account works the other way round.

## Flow

1. Receive the terminal id, transaction code, both accounts and the amount.
2. Lock the account to be debited, and wait if another transaction holds it.
3. Check whether the code was already processed.
4. Check the balance.
5. Write the code, the result and both lines together.
6. Release the lock and return the result.

Both checks happen after the lock is taken. A check made before waiting could be
out of date by the time the lines are written.

## Decisions

### Balance: add up the lines first, store it later

| Option | For | Against |
|---|---|---|
| Add up the lines on each read | Always matches the ledger | Slower as lines accumulate |
| Store the balance next to the lines | Fast at any size | Two sources that a bug can make differ |

Start with adding up the lines, measure, then store the balance and measure
again. Hypothesis to test: adding up 1 million lines takes about 100 ms.

### Concurrency: lock the debited account row in PostgreSQL

| Option | Why it was or was not chosen |
|---|---|
| Lock the row | Chosen: simple to reason about and needs no retry code |
| Check a version number on write | Rejected for now: needs retry code, and retries pile up on a busy account |
| `synchronized` in Java | Rejected: protects one running application, not two |

Transactions on the same debited account wait for each other. Payments by
different customers do not, even at the same merchant.

`@Transactional` alone is not enough. It makes the two lines succeed or fail
together, but at the default isolation level two transactions can still read the
same balance.

A unique constraint on terminal id and transaction code is the last line of
defence against processing a code twice.

## Assumptions

- VND only, stored as whole numbers.
- No fees or interest.
- Called only from inside the application, with no public API.
- A deposit is balanced by the bank's cash account.
- A reversal is refused when the account no longer holds enough money. A person
  handles that case.

## Slices

| # | Slice | Proof | Status |
|---|---|---|---|
| 1 | This design | Review | Done |
| 2 | Accounts, debit and credit lines, balance by adding up lines | A failure between the two lines leaves neither | To do |
| 3 | Refuse when money is short, lock the account | Two payments of 80,000 on 100,000 at once: only one succeeds | To do |
| 4 | Process each code once | The same code sent twice debits once | To do |
| 5 | Reversal | A wrong debit of 500,000 is reversed and the balance is restored | To do |
| 6 | Measure with 1 million lines, then store the balance | Numbers before and after, and the stored balance equals the sum of lines | To do |

## Open questions

- Which tool creates and changes the database tables? Decide before slice 2.
- Does a reversal need a link to the transaction it corrects? Decide before
  slice 5.
