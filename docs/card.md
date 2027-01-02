# Card design

`card` lets a customer pay a merchant with a debit card. It decides whether the
card may be used. `ledger` decides whether the money is there, and holds it.

Read this file and [ledger.md](ledger.md) before working on cards. Update it in
the pull request that changes a decision or finishes a slice.

## Problem

A customer has 100,000. At 9:00 the card pays 80,000 at shop A, which collects
the money only in the evening. At 10:00 the card pays 50,000 at shop B.

| Situation | Harm |
|---|---|
| Nothing records the promise to shop A | Shop B is accepted too, and the bank has promised more than the customer has |
| Shop A never collects the money | The customer cannot use 80,000 of their own money |
| Shop A collects after the promise has ended | The customer may have spent the money, so somebody loses it |
| The server stops after the money moved and before the promise is closed | The 80,000 is taken from the available money twice |
| Somebody copies the token that names the card | If the token is enough to pay, they can spend the customer's money |

## Requirements

1. A payment is accepted only when the customer has enough available money. Shop
   B is refused, because 100,000 minus the 80,000 held leaves 20,000.
2. A hold ends by itself after 7 days, so that the customer does not have to call
   the bank.
3. A merchant collects at most the amount held, and only once. What it does not
   collect is available again at once.
4. A merchant that collects after 7 days is paid only if enough money is still
   available. Otherwise it bears the loss, because it could have been on time.
5. Only the card itself can start a payment. Knowing its token is not enough.
6. A request sent again gets the first answer, even if the card was locked in
   between.

## Flow

### Pay by card

1. The terminal sends the transaction code, card token, merchant, amount, time,
   and two signatures over all of them: of the card and of the terminal. A terminal
   that is not proven is answered first, see [merchant.md](merchant.md#pay-by-card).
2. Find the card and check the signature. If it is wrong, reject the request and
   save nothing, so that a forged request cannot use up a code. The message is the
   same as for an unknown card, so that nobody can find out which tokens exist.
3. If the code already has an answer, return it.
4. Refuse if the terminal is blocked, the card is locked or expired, or it signed
   more than 5 minutes ago.
5. Ask `ledger` to hold the money. It refuses when too little is available.
6. Save the answer with its code and return it. No money has moved yet.

Steps 2 to 6 run in one database transaction. The code is checked before the
card, otherwise a resend could be refused while the money stays held. For the same
reason step 2 locks the card, so that a resend waits until the first answer is
saved.

### Collect the money

1. The merchant sends its account, a transaction code, the hold and the amount.
2. `ledger` moves the money and closes the hold together. See
   [ledger.md](ledger.md#holds).

The merchant is paid even if the card was locked after the payment. The bank had
accepted it, and the merchant may have handed over the goods. Locking a card stops
new payments only.

## API

`POST /card-payments`, with the amount in whole VND:

```json
{"terminalId": "terminal-1", "code": "A1", "cardToken": "card-1", "merchantId": 3, "amount": 80000,
 "signedAt": 1798596000, "signature": "Base64 of what the card signed",
 "terminalSignature": "Base64 of the same text, signed by the terminal"}
```

| Status | When | What the terminal does |
|---|---|---|
| 200 | `ACCEPTED` with a `holdId`, or `REFUSED` with a `reason` | Shows the answer. It is final |
| 400 | Something is missing or wrong, the card is unknown, or the card did not sign this | Corrects the request |
| 401 | The terminal is unknown, is of another merchant, or did not sign this | Stops. The shop asks the bank |
| 409 | The code was used for a different payment | Uses a new code |
| 5xx, or no answer | The bank failed, and the terminal cannot know if the money is held | Sends the same request again |

A refusal is 200, because the bank understood the request and decided. Terminals,
codes and card tokens have at most 64 letters, digits and dashes.

`POST /card-collections`:

```json
{"merchantId": 3, "code": "C1", "holdId": 1, "amount": 60000}
```

The statuses mean the same, except that merchants cannot be told apart yet, so there
is no 401. 200 is `ACCEPTED` with a `transactionId`, or `REFUSED`
when the hold has ended and the customer has too little for the whole amount.
400 is also the answer when the hold is already collected, is for another merchant
or holds less than the amount.

## Decisions

### Proof that the card is present: a signature

| Option | Why it was or was not chosen |
|---|---|
| Token and signature | Chosen: the private key never leaves the card, and the bank stores only the public key |
| Token only | Rejected: whoever copies the token can pay |
| A secret key shared by the card and the bank | Rejected: whoever reads the bank's database can sign. Real banks keep such keys in special hardware |
| Passkey | Rejected here: it needs a browser or phone where the user confirms. It suits the login of the admin UI |

The card signs with Ed25519, which is part of Java and has short keys. It signs
these values as UTF-8 text, one on each line, because the same JSON can be written
in several ways: terminal, code, card token, merchant, amount, and the time in
seconds since 1970.

A signature is accepted for 5 minutes. A shorter time would refuse customers when
the network is slow. A longer time helps whoever copied a request that never
reached the bank.

A copied request cannot be changed, because the signature covers all of it.
Sending it again moves no more money, because it has the same code. A signature
does not protect a stolen card, so a card can be locked.

### What belongs to which function

| `card` | `ledger` |
|---|---|
| Which account a card belongs to | How much an account has, and how much of it is held |
| Whether the card is locked or expired, and its signature | Holding, collecting and the end of a hold |

`card` defines an interface for what it needs. An adapter implements it by
calling `LedgerService`.

## Assumptions

- The token is made for this project and is not a card number. No card number is
  accepted or stored.
- A card can still be used on its last day, which ends at midnight in Vietnam.
  Nothing issues cards yet, so they are added to the database by hand.
- Tests create their keys when they run. No private key is committed.
- Terminals and merchants do not prove who they are yet (see
  [merchant.md](merchant.md)), so the API must run only
  on a developer's machine. Whoever knows a hold and its merchant could collect
  1 VND, which closes the hold and makes the merchant lose the rest.
- No PIN, no spending limits, and a merchant cannot cancel a hold.

## Slices

| # | Slice | Proof | Status |
|---|---|---|---|
| 1 | Hold money in the ledger | With 80,000 of 100,000 held, another hold or a payment of 50,000 is refused, also when both arrive at once | Done |
| 2 | API to pay by card, with the token only | On a real Tomcat 11, `curl` gets an accepted and a refused payment; a locked card is refused. See the [README](../README.md) | Done |
| 3 | The card signs each payment | A copied token can no longer pay, and a changed amount is rejected | Done |
| 4 | Collect the money, with its API | 60,000 of 80,000 held leaves the customer 40,000; a failure in between changes nothing | Done |
| 5 | End of a hold | After 7 days the money is available again; collecting late works only when enough is available | Done |
