# BaoFintech

A project to learn Java, core banking and card payments by building them. The
designs are in [docs/ledger.md](docs/ledger.md), [docs/card.md](docs/card.md) and
[docs/merchant.md](docs/merchant.md).

## Try it on your machine

You need Java 21 and Docker. Everything here is fake data, and the API has no HTTPS
and no limit on requests, so do not run it on a server.

```bash
./mvnw package
docker compose up --wait
docker compose exec postgres psql -U postgres -f /sample-data.sql
```

The last command creates a customer with 100,000, a merchant and `card-1`. Run it
again to start over, and then also repeat the next step.

A small program plays the card, the terminal and the merchant. First create the keys
of all three, and run the command that this prints, which gives the bank the public
keys:

```bash
java dev/CardTerminal.java new-key
```

Then pay 80,000 by card with `java dev/CardTerminal.java pay A1 80000`. The answer has
the `holdId`, a long number. Write it in place of `HOLD` below.

| Then try | Answer |
|---|---|
| `pay A1 80000` again | 200, `ACCEPTED` with the same `holdId`, and no more money is held |
| `pay A2 50000` | 200, `REFUSED`: only 20,000 is available |
| `pay A1 70000` | 409: the code belongs to another payment |
| `collect C1 HOLD 60000` | 200: the merchant has 60,000 |
| `collect C2 HOLD 60000` | 400: the hold was already collected |
| Copy the printed JSON of a collection, change `amount` and send it to `/card-collections` | 401: the merchant did not sign that |
| `pay A3 40000` | 200, `ACCEPTED`: the 20,000 that were not collected are free again |
| Copy the printed JSON of a payment, change `amount` and send it with `curl` | 401: the terminal did not sign that |

```bash
curl -i http://localhost:8080/card-payments -H 'Content-Type: application/json' -d 'the changed JSON'
```

A hold ends after 7 days. To see that, start over with the sample data and new
keys, and pay 80,000. Then pretend that the days have passed:

```bash
docker compose exec postgres psql -U postgres -c "UPDATE hold SET created_at = now() - interval '7 days', expires_at = now()"
```

| Then try | Answer |
|---|---|
| `pay A2 50000` | 200, `ACCEPTED`: the customer can use the money again |
| `collect C1 HOLD 80000` | 200, `REFUSED`: the merchant is late and only 50,000 is left |
| `collect C2 HOLD 50000` | 200: the merchant asks for less, with a new code |

To see what happens after a terminal is stolen, start over again, pay 80,000, and
block the terminal:

```bash
docker compose exec postgres psql -U postgres -c "UPDATE terminal SET blocked = true WHERE id = 'terminal-1'"
```

| Then try | Answer |
|---|---|
| `pay A2 10000` | 200, `REFUSED`: the terminal is blocked |
| `collect C1 HOLD 80000` | 200: the customer paid before the theft |

### Change the code

After changing the code, run `./mvnw package` and `docker compose restart tomcat`.
Stop everything and delete the data with `docker compose down -v`.
