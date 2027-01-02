# Ledger design

The ledger records every movement of money and answers how much each account
holds. It comes first because card payments need a balance to check.

The balance here is the **ledger balance**: money that has already moved. The
**available balance** is what is left of it after [holds](#holds).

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
2. No debit is lost when transactions run at the same time, and a customer or
   merchant account never spends more than it has available.
3. Each sender id and transaction code pair moves money at most once.
   - Same code, same content: return the first result, including a refusal.
   - Same code, different content: reject and move no money.

The sender is whatever asks for the transaction: a terminal, a bank counter or
the back office.

## Rules

- A transaction has one debit line and one credit line of the same amount, on
  two different accounts. Both are written, or neither is.
- The type of a transaction decides the sides, and swapped accounts are refused.
  A deposit debits the bank's cash and credits the customer. A payment debits
  the customer and credits the merchant.
- A transaction records when it happened, its type, the reason and who created
  it, so that a balance change can be explained later. The time is when it is
  written, not when the request started, so a payment that waited never looks
  older than the deposit it spent.
- Lines are only added, never changed or deleted. A mistake is corrected by a
  reversal, which is a new transaction in the opposite direction, followed by
  the correct transaction.
- A reversal links to the transaction it corrects and takes the accounts and
  amount from it. Each transaction can be reversed only once. The transaction
  code cannot prevent a second reversal, because two people would send two
  different codes.
- A reversal cannot be reversed. After a wrong reversal, write the correct
  transaction instead, so that nobody has to explain a chain of reversals.
- Customer and merchant balances never go below zero. A transaction without
  enough available money is refused and writes no lines.
- One transaction moves at most 1,000 billion VND. A mistyped amount without a
  limit could make a balance too large to read, and a reversal has to read it.
- The sender creates the transaction code before the first attempt and reuses it
  for every retry. A code created by the ledger would not work: when the
  response is lost, the sender never learns it.

Customer and merchant accounts are money the bank owes, so a debit lowers them
and a credit raises them. The bank's cash account works the other way round, and
the rule about never going below zero does not apply to it.

## Flow

1. Receive the sender id, transaction code, both accounts, the amount, and the
   type, reason and creator to record.
2. If the debited account must not go below zero, lock it, and wait if another
   transaction holds it.
3. Check whether the code was already processed.
4. If the account was locked, check its available balance.
5. Write the code, the result and both lines together.
6. Release any lock and return the result.

Both checks happen after step 2. A check made before waiting could be out of
date by the time the lines are written.

A deposit locks no account, so it writes the code before the lines instead of
checking for it.

## Holds

A hold promises part of a customer's money to one merchant. No money has moved,
so it is a row in its own table and not a debit or credit line.

- Available balance = ledger balance minus the holds that are open and have not
  ended. Every hold, payment and reversal checks it after locking the account.
- A hold records the customer, the merchant, the amount, the reason, who created
  it and when it ends, so that the bank can explain it to the customer.
- Collecting writes the two lines and closes the hold in one database
  transaction. It is a wrong request if the merchant is another one, the amount
  is above the hold, or the hold was already collected. Another merchant gets the
  same answer as for an unknown hold.
- Within its time, a hold always covers the merchant. After that, the merchant is
  paid only if the available balance is enough for the whole amount. A merchant
  that wants less has to ask again with a new code.
- Holds and collections are processed once per code, like every other request.
  They share the table of processed codes, so that one code cannot hold money and
  also move it.

## Decisions

### Holds: kept in the ledger

| Option | Why it was or was not chosen |
|---|---|
| In `ledger` | Chosen: every way of spending respects them, and the account is already locked here |
| In `card` | Rejected: money spent without the card would ignore them |
| In a module between `card` and `ledger` | Rejected: one more layer, and a direct call to the ledger would still ignore them |

A hold ends by its time, compared on each read. A nightly job that closes holds
was rejected: when it fails, customers cannot use their money.

### Hold numbers: random

A merchant that signs a collection with a wrong number gets an error. Somebody may
copy that request and send it again when a hold with this number exists. It would
close the hold for the wrong amount, and the merchant would lose the rest.

| Option | Why it was or was not chosen |
|---|---|
| Random, up to 2^53 - 1 | Chosen: a later hold practically never gets the wrong number, and requests keep their form |
| In order, and the merchant signs the time | Rejected: a hold made within the 5 minutes could still be closed, and a late resend would need a new signature |
| In order, and the merchant signs the code of the payment | Rejected for now: it is the strictest, but it changes the API and the ledger would have to know card payments |

If two holds ever got the same number, the second would fail, and sending the payment
again would draw a new one. With 1 million holds, a payment took 6.37 ms with numbers
in order and 6.29 ms with random ones (median of 5 rounds), which is no difference.

### Collected holds: closed by the transaction that collects them

| Option | Why it was or was not chosen |
|---|---|
| The transaction names its hold | Chosen: the row that moves the money also closes the hold, and a unique constraint allows that only once. A reversal names its transaction in the same way |
| The hold gets a status | Rejected: two rows would always have to agree. It would save 0.2 ms for each payment |

### Model: business rules live in domain objects

| Class | Responsibility |
|---|---|
| `Account` | How debits and credits change its balance |
| `LedgerTransaction` | What makes a transaction valid |
| `Funds` | The balance and the held part of an account, and whether the rest covers an amount |
| `Hold` | Whose money may be held, for whom and for how long |
| `TransactionResult`, `HoldResult` | The answer to a payment, a reversal or a hold: accepted or refused |
| `TransactionCode` | The sender id and code that name one request |
| `RequestInfo` | What every request brings: its code, a `Reason` and a `Creator` |
| `AccountId`, `HoldId`, `Amount` | Which account or hold, and how much money, above zero and within the limit |
| `ProcessedCode` | What a code asked for and the answer it got |
| `LedgerRepository` | An interface: what the ledger needs from storage |
| `JdbcLedgerRepository` | All SQL, through `JdbcClient` |
| `LedgerService` | The flow and its database transaction |

The rules can then be tested without a database. An account never loads its
lines, because one with a million lines would be slow. JPA is not used: lines
are only added, so tracking changes to objects brings nothing.

A value gets its own type when it has a rule, or when it could be mistaken for
another value. Swapping a `Reason` and a `Creator` does not compile. Two
`AccountId`s can still be swapped, and the rule about sides refuses that. A
balance stays a plain number, because it can be zero.

### Refusal: a returned result, not an exception

| Option | Why it was or was not chosen |
|---|---|
| Return a result | Chosen: a shortage is normal, and a refusal can be saved with its code |
| Throw an exception | Rejected: it rolls back by default, and the saved refusal would be lost |

A wrong request, such as an unknown account or a code reused for different
content, is still an exception.

### Balance: add up the lines on each read

| Option | For | Against |
|---|---|---|
| Add up the lines on each read | Always matches the ledger | Slower as lines accumulate |
| The same, with an index on the account | Also always matches, and reads only the lines of that account | Slower as the lines of that account accumulate |
| Store the balance next to the lines | Fast at any size | Two sources that a bug can make differ |

The index was chosen after measuring. The balance is not stored: a payment reads
only the balance of the customer, who has few lines, and a stored balance would
make payments to the same merchant wait for each other. Look at this again when
merchant balances are read often, or when reading one takes too long.

PostgreSQL chooses how to read before it runs a statement, which is called a
plan. After a few reads it shares one plan between all accounts. That plan
expects few lines, which is slow for a merchant with many, so every balance read
asks for a new plan.

| Where to ask for a new plan | Why it was or was not chosen |
|---|---|
| `SET LOCAL` in `balanceOf` | Chosen: next to the statement that needs it, and it ends with the transaction |
| A setting on every connection | Rejected: also plans every other statement anew, and a deposit took 1.25 ms instead of 0.95 ms |
| `setPrepareThreshold(0)` in the JDBC driver | Rejected: a payment is about 0.25 ms faster, but the code would depend on the PostgreSQL driver |

The numbers in this table come from a separate trial of three rounds. `SET LOCAL`
works only inside a transaction, which `LedgerService` always opens.

### Concurrency: lock the debited account row in PostgreSQL

| Option | Why it was or was not chosen |
|---|---|
| Lock the row | Chosen: simple to reason about and needs no retry code |
| Check a version number on write | Rejected for now: needs retry code, and retries pile up on a busy account |
| `synchronized` in Java | Rejected: protects one running application, not two |

Transactions on the same debited account wait for each other. Payments by
different customers do not, even at the same merchant. The bank's cash account
is not locked, otherwise every deposit would wait in one queue.

The lock is `FOR NO KEY UPDATE`. `FOR UPDATE` would also make a deposit wait for
a payment of the same customer, because the deposit's lines check the account
through a foreign key.

`@Transactional` alone is not enough. It makes the two lines succeed or fail
together, but at the default isolation level two transactions can still read the
same balance.

The lock alone is not enough either. `LedgerService` joins a database transaction
that its caller has open, and uses its isolation level. At `REPEATABLE READ` or
above, that transaction keeps seeing the balance from before the lock, so two
payments of 80,000 on 100,000 could both succeed. `lockAccount` therefore refuses
every level except `READ COMMITTED`, the default.

The primary key on sender id and transaction code is the last line of defence
against processing a code twice. This matters most for deposits, which take no
lock, and for one code sent for two customers, whose locks do not meet. A unique
constraint on the reversal link does the same for reversals.

### Processed codes: a table of their own

| Option | Why it was or was not chosen |
|---|---|
| Table `processed_code` | Chosen: a refusal can be saved, and it has no transaction |
| Columns on `ledger_transaction` | Rejected: a refused code would leave no trace, so a resend after a deposit would move money |

The key is the sender id and the code. The row keeps the type, both accounts and
the amount, which are the content that a resend is compared with. A reversal
also keeps the transaction it reverses, because two transactions can have the
same accounts and amount. An empty transaction id means the request was refused.

| Two requests save one code at once | Why it was or was not chosen |
|---|---|
| `ON CONFLICT DO NOTHING` | Chosen: the second writes no row, and the ledger decides what that means |
| Catch the duplicate key error | Rejected: PostgreSQL refuses every later statement in that transaction, so the first answer could not be read |

A payment may have written its lines by then, so it must be rolled back.

### Deposits: save the code before the money

| Option | Why it was or was not chosen |
|---|---|
| Save the code, then the lines | Chosen: a repeat waits at the code, has written nothing, and returns the first result |
| Save the code last, as payments do | Rejected: a repeat has already written its lines, so it can only fail |
| Lock the customer | Rejected: a deposit would wait for the customer's payments |

The code is saved without a transaction id, which is filled in before the
database transaction ends. Nobody else sees the empty id, which would mean
refused.

### Second reversal: an exception, not a result

| Option | Why it was or was not chosen |
|---|---|
| Throw an exception | Chosen: the request is wrong, and stays wrong however often it is sent |
| Return a refusal | Rejected: it would look like a shortage, which can succeed later |

A reversal locks the account that loses the money and checks its available
balance, as a payment does.

## Assumptions

- VND only, stored as whole numbers.
- No fees or interest, so two lines per transaction are enough.
- Both accounts are at this bank, and the merchant receives the money at once.
  Real card payments usually settle later, often between banks.
- One timestamp per transaction, with no separate posting date or value date.
- A reversal needs no approval by a second person.
- Called only from inside the application, with no public API.
- A deposit is balanced by the bank's cash account.
- A reversal is refused when the account no longer holds enough money. A person
  handles that case.
- This is closer to a subledger, which holds one record per customer account,
  than to a general ledger, which holds the bank's totals.

## Measurements

### Balance by adding up lines, without an index

`LedgerBalanceBenchmark` saves 1 million payments from 100,000 customers to one
merchant, which makes 2 million lines. Hypotheses, written before measuring:

- The merchant, with 1 million lines, takes about 100 ms.
- A customer, with 10 lines, takes almost as long, because PostgreSQL has to
  read the whole table to find them.

Median of 11 reads, after 5 reads to warm up, in three separate runs:

| Account | Run 1 | Run 2 | Run 3 |
|---|---|---|---|
| Merchant, 1 million lines | 61.7 ms | 61.9 ms | 64.5 ms |
| Customer, 10 lines | 44.7 ms | 42.5 ms | 42.0 ms |

Conditions: PostgreSQL 18 in Docker with default settings, on a machine with
4 cores, one read at a time, and the table (130 MB) already in memory.

Both hypotheses hold. The query plan shows that PostgreSQL reads all 2 million
lines for either account. It also uses three processes for one read, so many
reads at once will take longer than this. The next step is the index, because
it helps every account with few lines.

### Balance by adding up lines, with an index on the account

The benchmark now also measures a deposit, which only writes, and a payment,
which reads the balance of the customer first. Hypotheses, written before
measuring:

- A customer, with 10 lines, takes less than 1 ms.
- The merchant hardly changes, because its 1 million lines still have to be
  added up.
- A deposit gets slower by less than 10%, because each line also has to be added
  to the index.
- A payment gets faster by about 40 ms, the time it no longer spends on the
  balance.

Median of 51 runs, after 10 runs to warm up. Three rounds, each measured without
the index and then with it, under the same conditions as above:

| Action | Without index | With index | Hypothesis |
|---|---|---|---|
| Read the customer, 10 lines | 49.2, 53.2, 48.9 ms | 1.6, 1.1, 1.4 ms | Wrong, but close |
| Read the merchant, 1 million lines | 74.3, 76.4, 73.6 ms | 209.3, 203.3, 199.6 ms | Wrong: almost three times slower |
| Deposit | 3.7, 4.3, 3.5 ms | 3.4, 4.0, 2.8 ms | Holds: no slowdown to see |
| Payment | 54.2, 57.0, 49.3 ms | 2.6, 3.5, 2.1 ms | Holds: 47 to 54 ms faster |

- **Why the merchant got slower**: PostgreSQL plans the first five reads for the
  account it is given, then reuses one plan for every account. That plan expects
  about 80 lines, so it goes through the index line by line, even for 1 million.
  With a new plan for every read (`plan_cache_mode = force_custom_plan`), one run
  took 61.4 ms for the merchant and 1.0 ms for the customer.
- **What the index costs**: inserting 40,000 lines at once took 170 ms instead of
  112 ms (median of 5). That is about 0.0015 ms per line, too little to see in a
  deposit.
- **An index that also holds the side and the amount** was rejected: it takes
  77 MB instead of 17 MB, and the merchant is still slower than without an index.
  In `EXPLAIN ANALYZE`, which is slower than a normal read, it took 180 to 270 ms
  against 90 to 110 ms for the whole table.

The index stays, because every payment reads the balance of a customer. The next
step is a new plan for every balance read, because it helps the merchant.

### A new plan for every balance read

`balanceOf` runs `SET LOCAL plan_cache_mode = force_custom_plan` before it reads.
Hypotheses, written before measuring:

- The merchant is at least twice as fast as with a shared plan.
- A customer gets slower by less than 1 ms, for one more trip to the database and
  a new plan.
- A deposit does not change, because it reads no balance.
- A payment gets slower by less than 1 ms, because it reads one balance.

Median of 51 runs, after 10 runs to warm up. Three rounds, each measured with the
shared plan and then with a new plan. The machine was faster than in the
measurements above, so compare only the numbers in this table:

| Action | Shared plan | New plan | Hypothesis |
|---|---|---|---|
| Read the merchant, 1 million lines | 140.4, 139.4, 136.5 ms | 52.1, 43.8, 45.8 ms | Holds: about 3 times faster |
| Read the customer, 10 lines | 0.81, 0.70, 0.70 ms | 0.91, 0.89, 0.90 ms | Holds: 0.1 to 0.2 ms slower |
| Deposit | 1.77, 1.57, 1.57 ms | 1.87, 1.62, 1.66 ms | Holds: up to 0.1 ms apart, less than runs of one round differ |
| Payment | 1.85, 1.75, 1.72 ms | 2.16, 2.02, 2.06 ms | Holds: about 0.3 ms slower |

The database ran on the same machine. The extra trip costs more when it runs on
another one.

A balance is still added up on each read, so a merchant keeps getting slower as
its lines accumulate.

### Adding up holds, without and with an index on the customer

Every payment and every hold adds up the holds of the customer. A hold stays in
its table after it is collected or has ended, so the table keeps growing. The
benchmark now has 1 million holds, 10 for each customer. Hypotheses, written
before measuring:

- Without an index, a payment gets 20 to 40 ms slower, because PostgreSQL reads
  the whole table to find 10 holds.
- With an index, a payment takes at most 0.5 ms more than with an empty table.
- A hold behaves like a payment, because it reads the same.
- A deposit does not change, because it reads no holds.

Median of 51 runs, after 10 runs to warm up. Three rounds in one process, each
with the three states in a different order, so that none is always measured last.
Compare only the numbers in this table:

| Action | Empty table | 1 million holds, no index | 1 million holds, index | Hypothesis |
|---|---|---|---|---|
| Payment | 1.9, 2.2, 1.6 ms | 24.6, 25.5, 25.5 ms | 1.9, 1.8, 2.0 ms | Holds: 23 ms slower, then no slower |
| Hold | 1.5, 1.7, 1.3 ms | 25.3, 26.9, 23.4 ms | 1.5, 1.6, 1.5 ms | Holds: like a payment |
| Deposit | 1.4, 1.3, 1.1 ms | 1.7, 1.0, 1.7 ms | 1.6, 1.4, 1.2 ms | Holds: less than runs of one round differ |

The query plan shows that PostgreSQL reads all 1 million holds without the index,
with three processes for one read. With it, it reads 10. The index takes 11 MB
next to a table of 96 MB, and a new hold is not measurably slower to write.

### Leaving out collected holds

A collected hold must no longer count, so adding up the holds now looks for the
transaction that collected each one. In the benchmark all 1 million holds are
collected. Hypotheses, written before measuring:

- With 10 holds, a payment takes at most 0.2 ms more. The unique constraint has an
  index, so PostgreSQL looks up each hold there and does not read the table.
- With 1,000 holds, a payment takes 1 to 3 ms more, because there are 100 times as
  many lookups.

Two runs, each with new data. A number is the median of 5 rounds with 51 payments
each, after one round to warm up. Before and after took turns to go first:

| Payment by a customer with | Before | After | Hypothesis |
|---|---|---|---|
| 10 holds | 1.7, 1.8 ms | 1.9, 2.0 ms | Holds: 0.2 ms slower |
| 1,000 holds | 1.8, 1.8 ms | 2.7, 6.3 ms | Does not hold: 0.9 ms slower, or 4.5 ms |

- With 10 holds, most of the difference is planning: 0.16 ms instead of 0.03 ms.
- With 1,000 holds, PostgreSQL started a second process in one of the runs, which
  takes longer than the read itself. It decides this from a random sample of the
  table, so nobody can tell in advance.

This grows with every hold a customer ever had, so the next step measures again.

### Leaving out ended holds

Adding up the holds now skips those that have ended, before it looks for their
collections. Hypotheses, written before measuring:

- With 10 holds that have not ended, a payment takes at most 0.1 ms more.
- With 1,000 holds, of which 20 have not ended, a payment takes at most 0.5 ms more
  than with 10 holds, and PostgreSQL never starts a second process.

Three runs, each with new data, measured like the step before. The machine was
slower this time, so compare only the numbers in this table:

| Payment by a customer with | Before | After | Hypothesis |
|---|---|---|---|
| 10 holds, none ended | 2.9, 3.2, 2.8 ms | 2.7, 3.1, 2.9 ms | Holds: no slowdown to see |
| 1,000 holds, 980 ended | 9.6, 4.4, 3.8 ms | 3.1, 3.0, 3.1 ms | Holds: at most 0.4 ms more than with 10 |

PostgreSQL still reads all 1,000 holds of the customer, in about 0.1 ms, but looks
for the collections of only 20. It started no second process in these runs. It
could again for a customer with several thousand holds, because it cannot tell how
many have ended and guesses a third.

## Slices

| # | Slice | Proof | Status |
|---|---|---|---|
| 1 | Accounts, debit and credit lines, balance by adding up lines | A failure between the two lines leaves neither | Done |
| 2 | Refuse when money is short, lock the account | Two payments of 80,000 on 100,000 at once: only one succeeds | Done |
| 3 | Process each code once | The same code sent twice moves the money once | Done |
| 4 | Reversal | A wrong debit of 500,000 is reversed and the balance is restored; a second reversal is refused | Done |
| 5 | Measure with 1 million lines, add an index, then plan each balance read anew | Numbers before and after each step | Done |
