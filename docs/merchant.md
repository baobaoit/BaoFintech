# Merchant design

`merchant` proves which terminal and which merchant sent a request. Without it,
anyone who can reach the API could claim to be any of them.

Read this file and [card.md](card.md) before working on merchants. Update it in
the pull request that changes a decision or finishes a slice.

## Problem

Shop A has three terminals. Its customer paid 80,000 by card at 9:00, so the bank
holds that money for shop A. At 10:00 one terminal is stolen.

| Situation | Harm |
|---|---|
| Somebody who knows the hold and the shop collects 1 VND | The hold closes, and shop A loses 79,999 |
| Somebody sends payments in the name of a terminal | They use up its codes, so a real payment gets 409 |
| The stolen terminal cannot be told from the other two | The bank must block the whole shop, or nothing |
| A terminal may also collect | Whoever steals it can close the holds of the shop |

## Requirements

1. A payment is accepted only from a known terminal, and only for its own merchant.
2. Money is collected only by the merchant it is held for. A terminal cannot
   collect.
3. Blocking one terminal stops its new payments. The other terminals keep working.
4. Money held before the block can still be collected. The goods may already be
   with the customer.
5. A request sent again gets the first answer, even if the terminal was blocked in
   between.
6. The answer to a sender that is not proven does not tell which terminals exist.

### The time between theft and report

The terminal is stolen at 10:00, a card pays at 10:30, and the shop reports the
theft at 11:00. The bank cannot know if this was a real customer, but the shop can:

- It made the sale: it collects as usual.
- It did not: it does not collect, and the customer can use the money again after 7
  days.
- It collects anyway: the customer complains, and the bank can reverse the
  collection.

The thief gains nothing. The money can only go to shop A, collecting needs a key
that is not in the terminal, and every payment needs the signature of a card.

## Flow

### Pay by card

Only the new steps. The others stay as in [card.md](card.md#pay-by-card).

1. The card signs as before. The terminal signs the same text with its own key.
2. Before looking at the card, find the terminal, and check its signature and that
   it belongs to the merchant in the request. If not, answer 401 and save nothing.
3. If the code already has an answer, return it.
4. Refuse if the terminal is blocked, with 200 and a reason, like a locked card.

Step 2 locks the terminal in a way that payments share, so they do not wait for
each other. A block waits for the payments under way, and no payment is accepted
after it is saved. New payments do not queue behind a waiting block, so a flood of
requests delays it: 3 ms with one sender, about 1 second with 20 that never pause. A
real terminal sends one payment at a time.

### Collect the money

1. The merchant signs the word `collect`, its account, the code, the hold and the
   amount, one on each line.
2. Find the merchant and check the signature. If it is wrong, answer 401 and save
   nothing. Otherwise continue as before.

The word at the start keeps this signature from being used for another kind of
request later, such as a refund.

There is no time in this text. A copied collection can only give this merchant the
money it asked for, once. For a hold that does not exist, the bank saves nothing, so
hold numbers are random: a later hold does not get the wrong number that the merchant
once signed. See [ledger.md](ledger.md#hold-numbers-random). A card payment needs the
time, because it spends the money of somebody else.

## Decisions

### Proof of the sender: a signature

| Option | Why it was or was not chosen |
|---|---|
| A signature with the sender's own key | Chosen: the bank stores only public keys, the amount cannot be changed on the way, and cards already work like this |
| A secret API key in each request | Rejected: whoever sees one request can send others |
| A certificate for the connection (mutual TLS) | Rejected for now: Nginx would check it, so the application and its tests could not. It is common between companies and could be added in front |
| Login with a token that expires | Rejected: it suits people, such as in the admin UI. A terminal would need a secret to log in anyway |

### Two kinds of key

| Option | Why it was or was not chosen |
|---|---|
| Each terminal has a key, and the merchant has another for collecting | Chosen: a stolen terminal cannot collect, and blocking it does not stop the shop |
| One key for the merchant and all its terminals | Rejected: one theft stops the whole shop |
| Terminals collect too | Rejected: it is closer to real terminals, but a thief could close holds |

### Answer when the sender is not proven: 401

400 tells the sender to correct the content, and 401 that it is not accepted as the
sender. All reasons share one message: unknown, wrong signature or another merchant.

### What belongs to which function

| `merchant` | `card` |
|---|---|
| Merchants, terminals, their public keys, blocked or not | Cards, their rules, and the answer to a payment |
| Whether a signature proves the sender | When to ask, and what a blocked terminal means for a payment |

`card` defines an interface for what it needs, as it does for `ledger`.

## Assumptions

- A merchant has one ledger account, and its number names the merchant.
- Merchants, terminals and blocks are written to the database by hand, like cards.
  The admin UI will do this later.
- A terminal or merchant has one key. A new key replaces the old one at once.
- Keys are fake, made on the developer's machine and never committed.
- The API still runs only on a developer's machine. A signature does not hide the
  content, so a server also needs HTTPS and a limit on the number of requests.
- No refunds, and a merchant cannot cancel a hold.

### Simpler than real card payments

Written from general knowledge, not from the rules of a bank or card network.

| Here | Often in reality |
|---|---|
| One bank | The customer's bank, the shop's bank, and a card network between them |
| The merchant collects with its own key | The terminal sends its total at the end of the day, or the shop's bank collects. Online shops use a key of their own |
| Money is always held first | Many debit card payments move the money at once |
| A payment after the theft is treated as usual | The shop's bank may keep the money back while it investigates |
| A thief gains nothing | A thief may use refunds to send money to their own card |

## Measurements

### Check the terminal of each payment

Hypothesis: a payment takes less than 2 ms longer, for one more signature check and
one more read of the database.

Median of 201 payments in each round, after 300 to warm up, one at a time and
without HTTP. The database had 100,000 terminals. Payments with and without the check
took turns, so that both had the same conditions:

| Round | Without the check | With the check |
|---|---|---|
| 1 | 5.14 ms | 6.29 ms |
| 2 | 5.64 ms | 6.70 ms |
| 3 | 5.29 ms | 6.59 ms |
| 4 | 5.23 ms | 6.29 ms |
| 5 | 4.80 ms | 5.77 ms |

Conclusion: the hypothesis holds. The median of the rounds went from 5.23 to 6.29
ms, about 1.1 ms more. Many payments at the same time were not measured.

### Check the merchant of each collection

Measured in the same way and with the same hypothesis, with 100,000 merchants. The
five rounds took 3.02, 3.08, 3.79, 4.10 and 4.26 ms without the check, and 4.47,
4.45, 5.34, 5.54 and 5.53 ms with it. The hypothesis holds: about 1.4 ms more.

## Slices

| # | Slice | Proof | Status |
|---|---|---|---|
| 1 | The terminal signs each payment | An unknown terminal, a wrong key and another merchant get 401 and save nothing. Measure a payment before and after | Done |
| 2 | Block a terminal | Its new payment is refused, another terminal still works, a resend gets the first answer, and the hold from 9:00 is collected | Done |
| 3 | The merchant signs each collection | Another merchant and a terminal get 401, and the hold stays open | Done |
