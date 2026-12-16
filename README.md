# SecurePay API: Phase 1 (Database + first REST endpoints)

A small fintech backend you'll grow phase by phase: Spring Boot 3 + Java 21 + Oracle Autonomous Database.

What Phase 1 gives you:

| Piece | Where | What to learn from it |
|---|---|---|
| Schema (users, accounts, transfers, double-entry ledger, audit) | `src/main/resources/db/migration/V1__core_schema.sql` | Keys, constraints, indexes, CHECKs as a last line of defence |
| Seed data (3 accounts with balances) | `V2__seed_demo_data.sql` | How opening balances are posted through the ledger |
| Transfer endpoint | `service/TransferService.java` | DB transactions, row locks, deadlock-safe lock order, idempotency |
| Statement endpoint with paging | `service/AccountService.java` | Pagination, N+1 avoidance, read-only transactions |
| Error handling | `error/GlobalExceptionHandler.java` | Consistent error JSON, no stack-trace leaks |
| Tests | `src/test/.../TransferApiTest.java` | Integration tests against a real (in-memory) DB |
| SQL practice | `sql/phase1-practice.sql` | Joins, window functions, reconciliation, EXPLAIN PLAN, locks |

```
Controller (web/)  →  Service (service/)  →  Repository (repository/)  →  Oracle
   ≈ your View          ≈ ViewModel/UseCase       ≈ Data source / API client
```

---

## 1. Run it locally (no cloud needed)

You need **JDK 21** and **Maven**. On a Mac:

```bash
brew install openjdk@21 maven
```

Then, from this folder:

```bash
mvn test                 # runs the integration tests
mvn spring-boot:run      # starts on http://localhost:8080 with an in-memory Oracle-mode DB
```

IntelliJ IDEA Community also works: open the folder, let it import Maven, and run `SecurePayApplication`.

> The first `mvn` run downloads dependencies. If something fails to compile, paste the error to Claude.

### Try the API

```bash
# Account details
curl -s localhost:8080/api/v1/accounts/SP1000000001 | jq

# Transfer ₹2,500 from Asha to Rohan
curl -s -X POST localhost:8080/api/v1/transfers \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: 7f9c2b1e-0001' \
  -d '{"fromAccountNo":"SP1000000001","toAccountNo":"SP1000000002","amount":2500,"remarks":"Dinner"}' | jq

# Send the SAME request again: you get 200 + "replayed": true, and no second debit
# (same command as above)

# Statement (newest first, paged)
curl -s 'localhost:8080/api/v1/accounts/SP1000000001/statement?page=0&size=10' | jq

# Error example: insufficient funds → 422 with "code": "INSUFFICIENT_FUNDS"
curl -s -X POST localhost:8080/api/v1/transfers \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: big-1' \
  -d '{"fromAccountNo":"SP1000000002","toAccountNo":"SP1000000001","amount":199999}' | jq
```

Browse the tables at **http://localhost:8080/h2-console** (JDBC URL `jdbc:h2:mem:securepay`, user `sa`, empty password).

---

## 2. Set up Oracle Autonomous Database (Always Free)

### 2.1 Create the OCI account
1. Sign up at **cloud.oracle.com**. A card is needed for identity verification; Always Free resources aren't charged.
2. **Choose your home region carefully: it can't be changed later.** India South (Hyderabad) or India West (Mumbai) is fine.
3. Log in at least every few weeks. Oracle can reclaim accounts and resources left idle.

### 2.2 Create the database
1. Menu → **Oracle Database → Autonomous Database → Create Autonomous Database**.
2. Display name / database name: `securepaydb`.
3. Workload type: **Transaction Processing**.
4. Turn on the **Always Free** toggle. Make sure it's on before you click Create.
5. Set the **ADMIN** password (12–30 chars, upper + lower + number). Save it in your password manager.
6. Network access: leave **Secure access from everywhere**, with mTLS required (the default). That's what the wallet below is for.
7. Create, then wait for the status to turn **Available** (a few minutes).

### 2.3 Create an app user (never run your app as ADMIN)
On the database page → **Database actions → SQL**, signed in as ADMIN:

```sql
CREATE USER securepay IDENTIFIED BY "Choose-A-Strong-Pass1";
GRANT CREATE SESSION, CREATE TABLE, CREATE SEQUENCE, CREATE VIEW, CREATE PROCEDURE TO securepay;
ALTER USER securepay QUOTA UNLIMITED ON DATA;
```

Optional: to use the web SQL worksheet as `SECUREPAY`, go to **Database actions → Database Users**, edit SECUREPAY, and turn on **Web Access**.

### 2.4 Download the wallet
1. On the database page → **Database connection → Download wallet** (Instance wallet).
2. Set a wallet password, download the zip, and unzip it somewhere outside this repo, e.g. `~/oracle/wallet_securepaydb`.
3. Open `tnsnames.ora` in that folder. You'll see service names like `securepaydb_high`, `_medium`, `_low`, `_tp`, `_tpurgent`. Use **`securepaydb_tp`** (meant for OLTP apps like this one).

> **Never commit the wallet or passwords.** `.gitignore` already blocks `wallet*/` and `.env`.

### 2.5 Run against Oracle

```bash
export DB_SERVICE=securepaydb_tp
export TNS_ADMIN=$HOME/oracle/wallet_securepaydb
export DB_USER=SECUREPAY
export DB_PASSWORD='Choose-A-Strong-Pass1'

mvn spring-boot:run -Dspring-boot.run.profiles=oracle
```

On first start, Flyway creates the tables and seed data in your cloud DB, and records what it ran in `flyway_schema_history`. Run the same curl commands, then open **Database actions → SQL** and look at the rows.

If the connection fails:
- `ORA-01017`: wrong user or password.
- `ORA-12506` / timeouts: check that `TNS_ADMIN` points to the unzipped folder (the one containing `tnsnames.ora`, `cwallet.sso`, etc.).
- `Unable to resolve service`: `DB_SERVICE` must match a name in `tnsnames.ora`.

The Always Free DB allows about 20 concurrent sessions, which is why the pool size in `application-oracle.yml` is 5.

---

## 3. Phase 1 checklist (do these yourself; that's where the learning is)

**Understand**
- [ ] Read `V1__core_schema.sql` and explain why each constraint exists.
- [ ] Walk through `TransferService.transfer()` line by line: what goes wrong if you remove the lock? The fixed lock order? The idempotency check?
- [ ] Do all of `sql/phase1-practice.sql`, especially #4 (window functions), #5 (reconciliation) and #10 (locks by hand in two tabs).

**Build** (each one is a small, real feature)
- [ ] `V3__daily_limit.sql`: add `daily_limit NUMBER(19,2) DEFAULT 100000` to `accounts`, then enforce it in the service with a SUM over today's debits.
- [ ] `POST /api/v1/users`: create a user and their account in one transaction. Generate account numbers from an Oracle sequence.
- [ ] `POST /api/v1/transfers/{txnRef}/reverse`: a reversal posts **new** opposite ledger rows and marks the transfer `REVERSED`. Never edit old rows.
- [ ] A test proving two concurrent transfers can't overdraw an account (hint: `ExecutorService` + two threads, and remove `@Transactional` from that test class).

**Read**
- Oracle *SQL Language Reference*: the SELECT, joins and analytic functions chapters
- Spring Data JPA reference: "Query methods" and "Locking"
- *Designing Data-Intensive Applications*, chapter 7 (Transactions)

---

## Coming next

- **Phase 2:** signup/login, BCrypt, JWT access + refresh tokens, Spring Security, OpenAPI docs
- **Phase 3:** hybrid RSA-OAEP + AES-GCM payload encryption, HMAC request signing, column encryption, OCI Vault
- **Phase 4:** Docker, deploy to an OCI Ampere A1 VM, HTTPS with Caddy, GitHub Actions CI/CD
- **Phase 5:** system design (caching, queues, outbox pattern, scaling)
- **Phase 6:** SwiftUI client with certificate pinning, plus a React admin panel

_Built on Spring Boot 3.5. Spring Boot 4 is out; upgrading later is a good exercise in itself._
