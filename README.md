# BaoFintech

A project to learn Java, core banking and card payments by building them. The
designs are in [docs/ledger.md](docs/ledger.md) and [docs/card.md](docs/card.md).

## Try it on your machine

You need Java 21 and Docker. Everything here is fake data, and the API does not
check who calls it, so do not run it on a server.

```bash
./mvnw package
docker compose up --wait
docker compose exec postgres psql -U postgres -f /sample-data.sql
```

The last command creates a customer with 100,000, a merchant, `card-1`, and
`card-2`, which is locked. Run it again to start over.

Pay 80,000 by card:

```bash
curl -i http://localhost:8080/card-payments \
  -H 'Content-Type: application/json' \
  -d '{"terminalId": "terminal-1", "code": "A1", "cardToken": "card-1", "merchantId": 3, "amount": 80000}'
```

Then change the request and send it again:

| Change | Answer |
|---|---|
| Nothing | 200, `ACCEPTED` with the same `holdId`, and no more money is held |
| `code` to `A2`, `amount` to `50000` | 200, `REFUSED`: only 20,000 is available |
| `code` to `A3`, `cardToken` to `card-2` | 200, `REFUSED`: the card is locked |
| Only `amount` | 409: the code belongs to another payment |
| `code` to `A4`, `amount` to `80000.5` | 400: whole VND only |

### Let the card sign

A small program plays the card and the terminal. The first command creates the
keys of `card-1` and prints another command, which gives the bank the public key.
Run both again after starting over.

```bash
java dev/CardTerminal.java new-key
java dev/CardTerminal.java pay A5 10000
```

The bank does not check the signature yet, so `curl` can still pay without one.

### Change the code

After changing the code, run `./mvnw package` and `docker compose restart tomcat`.
Stop everything and delete the data with `docker compose down -v`.
