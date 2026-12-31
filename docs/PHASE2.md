# Phase 2 verification and debugging guide

Run separately from the ShopSphere root with Java 21, Maven and Podman running. Each script launches PostgreSQL 17 on a random loopback port with fresh credentials, applies Flyway migrations and stops its temporary container on exit. Each service has its own POM. A default Maven build alone does not run these IT classes.

```powershell
.\scripts\Verify-InventoryStock.ps1
.\scripts\Verify-Order.ps1
.\scripts\Verify-Payment.ps1
```

## 2.4–2.9 Inventory

|Experiment|Observation|Reason|
|---|---|---|
|2.4 Stale writes|Two winners, final stock zero|T1 and T2 both read 1 before either writes. T1 sets 0 and commits. T2 sets 0 again. A nonnegative constraint misses this lost update.|
|2.5 Monitors|Shared monitor admits one, separate monitors admit two|The test uses separate monitor objects in one JVM to represent independent instances. The lock must span commit even in one JVM.|
|2.6 Version check|One matching version|Both read version 0. The first update increments it. Zero rows on the second means reload and reconsider the business decision.|
|2.7 Row locks|One commit and one PostgreSQL 40P01|T1 locks A, T2 locks B, then each waits for the other's row. Acquire rows in common SKU order and retry the whole aborted transaction with a bounded budget.|
|2.8 Last item|100 stale successes versus one reservation|The stale test synchronizes 100 reads. The protected run queues 100 attempts on 12 workers and four connections. This measures correctness, not throughput.|
|2.9 Expiry|One release, then zero|Deleting expired holds and restoring grouped quantities in one transaction prevents double credit. SKIP LOCKED lets other workers take different holds.|

In IntelliJ inspect InventoryIT.race and Reservations.reserve. Each Spring transaction uses a connection on the worker thread. PostgreSQL rechecks available >= quantity after waiting for a competing update. Inspect changed before inserting the hold. Failure during insert rolls back the decrement. The expiry test moves the deadline into the past. Set inventory.expiry.enabled=true with postgres to run batches of at most 100 every five seconds. Monitor overdue holds and connection waits. The timer itself was not load tested. Reservation IDs must be unique. This method does not replay prior holds.

## 2.10–2.17 Order

Order listens on loopback port 8082. The postgres profile enables the API. X-Buyer is a local identity fixture. Replace it with verified identity before exposing this API. The client generates a fresh UUID per intentional purchase and preserves it through double clicks and gateway retries.

```http
POST /api/orders
Content-Type: application/json
X-Buyer: 00000000-0000-4000-8000-000000000001
Idempotency-Key: 00000000-0000-4000-8000-000000000002

{"productId":1,"quantity":2}
```

* 2.10–2.12 Break at Orders.create. The server validates quantity and fetches the product by ID. Catalog owns price. A pending snapshot survives later price changes. Orders.decide permits one terminal transition by matching PENDING in SQL.
* 2.13–2.15 Two distinct keys generate two purchases. Two concurrent handlers using the same buyer and key converge on one row. Product ID and quantity form an unambiguous fingerprint for this operation. PostgreSQL uniqueness survives independent handlers and Redis outages. The original HTTP 201 body always reflects creation, even if current state has changed. Changed payload or a key older than 24 hours returns 409. Rows remain retained to prevent accidental reuse. This policy requires a future retention plan.
* 2.16 Before insert there is no durable claim to abandon. After commit the snapshot is the receipt. RestartIT runs in a second Maven invocation against the same database with Catalog unreachable. Two first-time callers can still issue duplicate reads. A failed Catalog call leaves no partial order.
* 2.17 RestTemplate and RestClient both decode the same local HTTP fixture. Both block the caller. RestClient uses a fluent API with explicit connect and read timeouts here. A missing product yields 404. Inspect Catalog.lookup before any write. The fixture follows ProductController's response shape. No live Catalog was required.

## 2.18–2.22 Sandbox Payment

Payment listens on loopback port 8083. Only fake money is supported. The local ledger simulates a provider in a separate table in Payment's database. No real cards, remote gateway or signed provider webhooks are involved.

```http
POST /sandbox/payments
Content-Type: application/json

{"orderId":"00000000-0000-4000-8000-000000000003","amount":24.60,"currency":"INR"}
```

* 2.18–2.19 One attempt and one provider result per order. Changed amount or currency conflicts. A decline is terminal for this exercise. Production retries after decline need a separately authorized attempt identity.
* 2.20 Break in Sandbox.charge after the independent insert. LOSE_RESPONSE throws a simulated timeout. UNKNOWN means investigate before promising success or issuing a new charge.
* 2.21 POST /sandbox/payments/{id}/callbacks/{event} records the event UUID transactionally. A repeated event can recheck status but cannot apply another terminal transition. Provider status is authoritative.
* 2.22 POST /sandbox/payments/{id}/reconcile checks the ledger and settles only UNKNOWN. Monitor the unresolved count. Missing provider records remain unknown. Retry submission with the same identity to recover a crash before provider acceptance. Reconciliation is manual.

For persistent local runs provision separate databases with service-specific migrator and app roles first. Each application-postgres.properties names its own URL and password environment variables. The test scripts are disposable. No shared database, automated cross-service checkout or event transport has been configured.

## Review questions

1. Why can the final stock count be zero even when 100 purchases reported success?
2. What would change if creation and the replay record required two independent commits?
3. How would you recover an UNKNOWN payment if callbacks stopped arriving?
