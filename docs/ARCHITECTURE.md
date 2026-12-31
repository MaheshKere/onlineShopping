# Unit 0.1 · What does an order promise?

**Current** — Product Catalog has an independent Maven build at services/product-service/pom.xml with verified non-web startup and a dedicated PostgreSQL database. The products table exists. Local product creation is available. Inventory has a separate executable bootstrap. No event, cache or deployment exists yet. The diagrams describe the target.

**Outcome** — explain who can make each business promise and follow a purchase when a dependency stops responding.

## Business scope

A shopper can discover an item, save it, supply an address, apply an offer, buy it and follow delivery or cancellation and refund. Admins manage products, categories, prices, inventory, discounts, orders and refunds and inspect sales and audit history. Identity and simulated payment providers and delivery and email integrations are external participants. See [full requirements](../MASTER_PROMPT.md) for registration, login, search, filtering, sorting, reviews, history and all other features.

Suppose a customer saw a price of ₹800 yesterday and two customers now want the last unit. A product page can describe the item. It cannot promise the old price, reserve stock or prove payment. If a browser simply called three write APIs in sequence, closing the tab midway could leave a hold or a charge with no visible outcome. The server needs a durable record of the customer's intent and a way to finish or recover it.

## Planned boundaries

A bounded context is the part of the business where a term has one precise meaning. The same SKU (sellable item identifier) links different facts. A catalog price can change tomorrow while a confirmed order must still show what was agreed yesterday.

|Owner|Why it exists and which facts it controls|
|---|---|
|Product Catalog|Describe and discover products. Own SKU, descriptions, categories, active price and proposed review data.|
|Inventory|Promise scarce units. Own stock, holds, deadlines, releases and committed allocations.|
|Order|Remember purchase intent and coordinate checkout. Own order lines, accepted prices, address snapshot, status, history and workflow progress.|
|Payment|Track money separately from order status. Own attempts, sandbox provider references, callbacks and refunds.|
|Cart|Remember editable purchase intent. Own items and quantities, with wishlist provisionally here.|
|Notification|Deliver email independently. Own message intents, attempts and delivery outcomes.|
|Shipping|Manage fulfillment. Own shipments, tracking identifiers and delivery status.|
|Coupon|Control promotion eligibility, discount rules and redemptions.|
|Identity / Keycloak|Manage registration, login, credentials, identities and roles. Keep address book ownership open pending profile design.|
|API Gateway|Route public requests and apply entry policies. Own routing configuration and no commerce records.|

Each persistent service controls its own database, credentials and migrations. Local databases may share one PostgreSQL process. Exchange IDs, APIs and events, never JPA entities or database access. Proposed sales reporting uses locally owned projections (readable copies built from events). Each service records its own audit actions. Profile, reporting and review boundaries need review before implementation.

## Target overview

Solid arrows show direct calls or access. Dotted arrows show selected event paths. Kafka transports records. It does not decide order status. Separate service stores are implicit.

```mermaid
flowchart LR
    UI[Customer and admin UI] --> G[API Gateway]
    UI --> K[Keycloak]
    G --> C[Product Catalog]
    G --> A[Cart]
    G --> O[Order]
    G --> I[Inventory]
    G --> D[Coupon]
    G --> S[Shipping]
    C --> R[(Redis cache)]
    O --> C
    O --> D
    O -.-> B[Kafka]
    B -.-> I
    I -.-> B
    B -.-> P[Payment]
    P --> M[Sandbox provider]
    P -.-> B
    B -.-> O
    B -.-> S
    S -.-> B
    B -.-> N[Notification]
    N --> E[Email sandbox]
```

**Synchronous** means the caller waits for a reply. Use it when a screen needs data now or a checkout decision needs a current quote. Parallel reads can reduce waiting but every required dependency can delay checkout. If validation fails, do not silently accept an increased price. A quote version and validity policy are design work.

**Asynchronous** means a later message carries work or an outcome. A Kafka event reports a fact already recorded. A command asks a particular participant to act. The UI can show pending while workers continue. This reduces simultaneous availability requirements but adds delays, duplicate delivery, schema compatibility and diagnosis work.

## Proposed purchase sequence

Illustrative names, no established API contracts. Each arrow through Kafka represents a separate publish and consume. Order coordinates this candidate flow. We will compare choreography before choosing a durable Saga design. A Saga is a series of local business steps with recovery actions.

```mermaid
sequenceDiagram
    actor U as Customer
    participant G as Gateway
    participant O as Order
    participant C as Catalog
    participant D as Coupon
    participant B as Kafka
    participant I as Inventory
    participant P as Payment
    participant X as Sandbox
    participant S as Shipping
    participant N as Notification
    U->>G: Submit purchase intent
    G->>O: Authenticated checkout
    O->>C: Validate SKU and price
    C-->>O: Current quote
    opt Coupon supplied
        O->>D: Validate offer
        D-->>O: Eligibility and discount
    end
    alt Quote unacceptable
        O-->>G: Request correction or acceptance
        G-->>U: Show revised terms
    else Terms accepted
        O->>O: Record PENDING order and event
        O-->>G: Order ID and status
        G-->>U: Pending
        O-->>B: OrderCreated
        B-->>I: Request reservation from order details
        alt Out of stock
            I-->>B: InventoryReservationFailed
            B-->>O: Reject without charging
        else Reserved
            I-->>B: InventoryReserved
            B-->>O: Hold recorded
            O-->>B: Initiate payment
            B-->>P: Start attempt
            P->>X: Process sandbox payment
            alt Confirmed success with valid hold
                X-->>P: Paid
                P-->>B: PaymentCompleted
                B-->>O: Record success and confirm
                O-->>B: OrderConfirmed
                B-->>I: Finalize allocation
                B-->>S: Start fulfillment
                S-->>B: ShipmentCreated
                B-->>N: Send tracking email
            else Definitive decline
                X-->>P: Declined
                P-->>B: PaymentFailed
                B-->>O: Begin cancellation
                O-->>B: Release reservation
                B-->>I: Release hold
                I-->>B: InventoryReleased
                B-->>O: Finish cancellation
            else Response missing
                P->>P: Record unknown outcome for reconciliation
            end
        end
        U->>G: Check status
        G->>O: Read customer order
        O-->>G: Latest recorded state
        G-->>U: Show progress
    end
```

The diagram assumes the hold remains valid on the success path. Expiry during payment, late success, refund recovery, coupon consumption and cancellation races need explicit transition rules before release. Independent consumers may finish in different orders.

## Engineering constraints

- Correctness takes priority for price validation, BigDecimal totals, stock, charge, refund and cancellation decisions. Stock must never go negative. One purchase intent creates at most one order. Repeated API calls, provider callbacks, Kafka events and recovery actions must not repeat business effects. This property is called idempotency.
- A transaction in one database cannot reverse a provider charge. Across reservation, payment and confirmation, each participant commits locally. Other services may temporarily show an older state. Plan durable workflow progress, reliable publication, reconciliation and visible pending status. A timeout is an unknown outcome.
- Redis is a candidate for repeated catalog reads, temporary cart acceleration and rate limits after measurement. Stale search results may be acceptable within an agreed window. Cached stock or price cannot authorize checkout.
- Plan bounded waits, isolated resource pools and circuit breakers for slow dependencies, with limited retries only when safe. Protect customer data with authenticated identity, resource ownership and role checks at services. Trace requests and events with correlation IDs and monitor queue age, pending orders, latency, errors and saturation.
- Scale read replicas of the application independently behind a load balancer. More instances consume more database connections. Partition event work where ordering permits. A single contested SKU still needs authoritative coordination. Establish latency, availability, recovery and throughput targets from measurements and business needs. No targets or capacity are verified yet.

## Two simulated situations

|Symptom and impact|Investigation|Mitigation and prevention|
|---|---|---|
|Old listing price surprises buyers|Compare quote versions, invalidation logs and mismatch counts to identify stale cache vs recent edit.|Refresh listing and ask for acceptance. Enforce server validation and monitor cache age.|
|Tracking email missing after dispatch|Trace shipment ID through publish and delivery logs. Check lag, provider errors and oldest pending message.|Expose tracking in order history. Recover delivery independently and alert on backlog. Preserve the paid order.|

## Discussion and evidence

A [senior Java candidate report from EXL, May 2026](https://www.jointaro.com/interviews/companies/exl/experiences/senior-java-backend-engineer-noida-uttar-pradesh-may-1-2026-no-offer-neutral-bda63a8a/) describes project failure analysis, Kafka flow and architecture follow-ups. This is anecdotal. The five assessment problems are original practice scenarios, not attributed to an employer.

For an independent walkthrough, pick any arrow and name the owner, what evidence it has and what remains uncertain. There is no live request or debugger breakpoint yet.

## Catalog startup

Unit 1.2 keeps the entry point in com.shopsphere.product alongside package-info.java. That file documents ownership. The application class sets the default component scan boundary.

```mermaid
flowchart LR
    A[Boot JAR launcher] --> B[ProductServiceApplication.main]
    B --> C[SpringApplication.run]
    C --> D[Load environment]
    D --> E[Refresh application context]
    E --> F[Run startup callbacks and return]
    D -->|Missing required file| G[Fail startup]
```

@SpringBootApplication combines Boot configuration, component scanning and conditional auto-configuration. During refresh Spring registers bean definitions and creates eager singletons. The core starter keeps the process lightweight until HTTP is needed. A deployment expecting a continuously running server would restart this process repeatedly.

In IntelliJ use JDK 21 and break at main on the main thread. Step into SpringApplication.run(String... args) and inspect the environment and context at refreshContext. Step over refresh and inspect context.isActive(). The smoke test uses the real main method and checks one Catalog configuration bean. Running the JAR separately also checks the Maven plugin packaged the launcher and dependencies.

To reproduce the startup failure, append --spring.config.location=file:./missing-catalog-unit12.properties to the README launch command. A required file is absent, so configuration loading fails before refresh and the process exits 1. Check the configured path and deployment mount before restarting. Remove the test argument to recover. Keep required configuration mandatory.

## Unit 1.3 · Catalog database

A separate local instance costs more memory than a shared cluster but isolates Catalog credentials, data and lifecycle. Podman limits it to one CPU and 384 MiB. The default profile excludes JDBC auto-configuration so the bootstrap test works offline. The postgres profile enables HikariCP with zero minimum idle connections and four maximum per JVM. Four is a local budget. Ten instances could use forty connections.

```mermaid
sequenceDiagram
    participant T as CatalogDatabaseTests
    participant J as JdbcTemplate
    participant H as HikariCP
    participant P as PostgreSQL catalog
    T->>J: queryForMap
    J->>H: Borrow connection
    H->>P: Authenticate catalog_app on new connection
    J->>P: SELECT database, role and privileges
    P-->>J: One row
    J->>H: Return connection
    J-->>T: Verify identity and restrictions
```

In IntelliJ break at CatalogDatabaseTests.connectsAsRestrictedCatalogRole and DataSourceUtils.doGetConnection on the test thread. Inspect identity after stepping over the query. The single read uses auto-commit with no explicit Spring transaction. Closing the logical connection returns it to the pool. Pool acquisition waits up to three seconds. A pool timeout can indicate busy borrowers even with a healthy server. Check active and waiting counts before increasing the limit. An authentication error instead calls for checking the role and local credential. A Started log alone cannot establish access.

## Unit 1.4 · Versioned product schema

Manual SQL can leave one environment missing a column. The versioned file db/migration/V1__create_products.sql travels with the service. The local verification process receives two credentials. A deployment can isolate migration credentials in a separate job.

```mermaid
flowchart LR
    A[postgres and migrate profiles] --> B[Flyway validates history]
    B --> C[Apply pending migrations as catalog_migrator]
    C --> D[Record version and checksum]
    D --> E[JdbcTemplate tests as catalog_app]
```

Keep applied V1 unchanged. On checksum failure compare the deployed migration with source control, restore the original file and add a new version for intended changes. Validation checks recorded migrations and cannot detect every manual schema edit.

One case-sensitive SKU identifies a listing. Identity IDs may have gaps after rollback. Numeric with a range and round check rejects fractional cents before storage. The initial two-decimal policy excludes higher precision currencies. Currency checks format only. The application has SELECT, INSERT and UPDATE. Inventory owns quantity.

In IntelliJ inspect ProductMigrationTests.schemaIsCurrentAndRestricted after context startup. Check flyway.info().pending() and the JDBC role. Each write test runs in a separate transaction rolled back after the test. The migration commits independently.

## Unit 1.5 · Mapping the V1 table

Product uses field access because @Id is on a field. Hibernate uses the protected constructor when loading rows. The public constructor checks new listings and normalizes prices without rounding. Database constraints still matter for writes outside Java. Currency validation checks format only. PostgreSQL numeric can return varying scales, so compare monetary values numerically.

```mermaid
sequenceDiagram
    participant T as ProductMappingTests
    participant H as Hibernate
    participant P as PostgreSQL
    T->>H: persist in test transaction
    H->>P: INSERT products
    P-->>H: generated id
    T->>H: flush then clear
    T->>H: find by id
    H->>P: SELECT products by id
    P-->>H: row
    H-->>T: different instance
    T->>H: test framework rolls back
```

In IntelliJ break before persist and after clear. Watch product.getId() and em.contains(product). IDENTITY matches V1 but requires an insert to obtain the key, limiting insert batching. Flush synchronizes SQL without committing. Clear detaches objects so the first-level cache cannot satisfy find. The test verifies a reload within the same transaction, not visibility to another transaction.

Run migrations before dev startup. On schema validation failure check the active database and Flyway history before correcting migrations. Hibernate validation catches mapping mismatches such as missing columns but does not cover all CHECK constraints. Open Session in View is disabled.

## Unit 1.6 · ProductRepository

A listing needs a stable generated ID and a lookup by its case-sensitive business key. Extending Repository with selected signatures avoids exposing delete and unrestricted findAll. JpaRepository would offer more built-in methods but would include operations beyond this contract. The database unique constraint arbitrates duplicate SKUs even if two callers both see an empty lookup.

```mermaid
flowchart TD
    A[Spring Data proxy] --> B[SimpleJpaRepository.save]
    B --> C{Product ID null?}
    C -->|Yes| D[EntityManager.persist]
    C -->|No| E[EntityManager.merge]
    A --> F[Derived findBySku query]
```

In IntelliJ break at SimpleJpaRepository.save and inspect entityInformation.isNew(entity) in each test. Product has no version field or custom newness strategy. A new product needs an INSERT to receive its identity. For a detached product merge copies state into a managed instance. The original stays detached. An unchanged merge need not issue an UPDATE. The surrounding test transaction keeps the returned instance managed until clear or transaction end.

For SQL output set $env:SPRING_JPA_SHOW_SQL='true' in a temporary PowerShell session and run the README verification script. Expect a deliberate SQLSTATE 23505 in the duplicate test. Spring translates it to DataIntegrityViolationException. Other integrity failures share this exception, so inspect the constraint before attributing a failure to an existing SKU. Roll back the failed transaction before further work.

## Unit 1.7 · Dev creation endpoint

```mermaid
sequenceDiagram
    participant C as Client
    participant F as CatalogWriteFilter
    participant W as ProductController
    participant S as ProductService proxy
    participant P as PostgreSQL
    C->>F: POST /api/products
    F->>W: Authorized JSON via DispatcherServlet
    W->>S: create(validated Product)
    S->>P: Begin transaction and insert via repository
    P-->>S: Generated id
    S->>P: Commit
    S-->>W: Saved product
    W-->>C: 201 and Location
```

Break in doFilterInternal, ProductController.create and ProductService.create on the Tomcat worker thread. Inspect sku and generated id without inspecting credentials. The service transaction ends before MVC serializes the response. PostgreSQL resolves racing inserts. A duplicate rolls back and returns 409 only for SQLSTATE 23505 and products_sku_key. A lost response after commit can lead to 409 on retry. SKU uniqueness alone cannot identify a retry.

The shared local bearer token provides no user identity or role separation. Keep HTTP on loopback. The local cap of 16 workers can still queue on four database connections. A test transaction surrounds MockMvc calls, so those tests verify rollback-safe behavior rather than externally visible commits.

## Unit 1.8 · Request validation

```mermaid
flowchart LR
    F[CatalogWriteFilter] -->|Valid bearer| J[Jackson reads JSON]
    F -->|Missing or wrong| U[401]
    J -->|Malformed| B[400]
    J --> V[Validate CreateProduct]
    V -->|Invalid fields| B
    V -->|Valid| C[Controller and transactional service]
```

In IntelliJ break at chain.doFilter, RequestResponseBodyMethodProcessor.resolveArgument and ProductController.create. On the request thread inspect the binding result for a negative price. Spring MVC raises MethodArgumentNotValidException before invoking the controller. Malformed JSON fails earlier with HttpMessageNotReadableException. Neither path invokes the product write transaction.

The record removes insignificant decimal zeros before @Digits. CodePointLength is Hibernate Validator specific and counts supplementary characters consistently with the entity. Keeping entity and SQL checks protects non-HTTP paths but requires keeping boundaries aligned. Duplicate SKUs remain a database decision.

## Unit 1.9 · Problem details

```mermaid
flowchart LR
    F[CatalogWriteFilter] -->|Unauthorized| P[CatalogProblems]
    F -->|Authorized| D[DispatcherServlet]
    D -->|Known failures| A[CatalogExceptionHandler]
    A --> P
    D -->|Other MVC failures| B[Boot problem advice]
```

Break in CatalogWriteFilter before mapper.writeValue for missing credentials. The request never enters MVC. For invalid fields break in CatalogExceptionHandler.validation and inspect the binding result. Both paths use the same ProblemDetail builder. The servlet thread writes a 401 with a Bearer challenge directly. MVC serializes handler results through its message converters.

The initial validation test received about:blank because Boot advice handled the exception first. Order -1 gives Catalog handlers priority while preserving Boot defaults for other MVC exceptions. Duplicate detection requires SQLSTATE 23505 and products_sku_key. Changing that constraint name requires updating the handler. An unexpected integrity failure gets a generic response and a server-side log.

## Unit 1.10 · Retrieve a listing

```mermaid
sequenceDiagram
    participant C as ProductController
    participant S as ProductService proxy
    participant R as ProductRepository
    participant H as CatalogExceptionHandler
    C->>S: getById after positive long validation
    S->>R: findById in read-only transaction
    alt Listing exists
        R-->>S: Optional with Product
        S-->>C: Transaction ends before DTO mapping
    else No row
        R-->>S: Empty Optional
        S-->>H: MVC resolves ProductNotFoundException
    end
```

The dev filter checks POST only. A loopback GET uses the Tomcat request thread. Break in ProductService.getById and SimpleJpaRepository.findById. Inspect the Optional and step into productNotFound for an absent ID. A cold primary key lookup uses a SELECT through Hibernate and HikariCP. The read-only hint allows optimizations and does not replace database permissions. Database failures propagate separately. With open-in-view disabled the shared response reads only loaded scalar fields. No Inventory lookup or stock guarantee.

## Product lifecycle

Unit 1.11 uses ProductLifecycleTests to trace state without changing live listings.

```mermaid
stateDiagram-v2
    [*] --> Transient: new Product
    Transient --> Managed: persist
    Managed --> Detached: detach or clear
    Managed --> Removed: remove
    Detached --> Managed: merge returns a managed copy
```

For the same identifier in one persistence context, find reuses a managed object. After detach a change to the original was ignored. Reloading issued one SELECT. The removed state was inspected before rollback. No DELETE was executed and catalog_app still lacks that privilege.

Break at changePrice and EntityManager.flush in ProductLifecycleTests. Inspect em.contains(product), the price and Hibernate DefaultFlushEntityEventListener.dirtyCheck. In ordinary snapshot tracking Hibernate compares loaded state with current state. JDBC on the same transaction saw 1.00 before flush and 2.50 afterward. Rollback undid both INSERT and UPDATE. A generated ID can still be consumed.

In ProductCommitIT the writer flushes 10.00 over a committed 1.00. A REQUIRES_NEW read suspends the outer transaction on the same thread and borrows another connection. PostgreSQL returns the previous committed price until the writer commits. The next transaction sees 10.00. Nested transactions of this form need spare pool capacity. This is a test technique.

Hibernate emitted UPDATE public.products SET currency=?,name=?,price=?,sku=? WHERE id=? even though only price changed. Static SQL supports statement reuse. Without version checks a stale writer could overwrite another change. No concurrent update protection or public update endpoint was introduced.

## Unit 1.12 · Bounded product pages

```mermaid
flowchart LR
    A[GET collection] --> B[Validate page and sort]
    B --> C[Read-only ProductService.list]
    C --> D[Repository findAll with PageRequest]
    D --> E[Ordered PostgreSQL page and optional count]
    E --> F[ProductPage DTO]
```

Break in ProductService.list and SimpleJpaRepository.readPage. Inspect pageable.getOffset(), page size and ordering. With SQL logging enabled the two one-item pages ordered by price DESC and id DESC each triggered a count. A short first page allowed inferring the total. Page supplies total pages. A Slice can fetch one extra row to infer whether more results exist without reporting totals.

Separate HTTP requests do not share a snapshot. Inserts or price changes may shift offsets even with a unique tie-breaker. Deep offsets can require scanning many rows. Consider cursor pagination if measurements justify it. The local page cap limits requests, not the cost of counting all rows.

## Unit 1.13 · Dynamic listing filters

```mermaid
flowchart LR
    A[GET parameters] --> B[Validate ProductFilter]
    B --> C[Read-only ProductService.list]
    C --> D[Specification and PageRequest]
    D --> E[Filtered ordered page]
    D --> F[Filtered count if needed]
```

Break in ProductFilter.specification inside the lambda. Root identifies the product, CriteriaBuilder constructs optional predicates and cb.and combines them. An absent predicate leaves the listing unrestricted by that field. The repository declares only the paged specification signature. Separate derived methods would multiply with each optional field combination. PostgreSQL applies conditions before pagination so totals reflect matching rows. Parameter binding handles SQL values while LIKE escaping preserves literal user text. Lowercase substring searches can require scanning many rows. No new index or performance claim.

## Unit 1.14 · Category fetch plans

```mermaid
erDiagram
    CATEGORY o|--o{ PRODUCT : classifies
    CATEGORY {
        bigint id PK
        varchar name UK
    }
    PRODUCT {
        bigint id PK
        bigint category_id FK
    }
```

Catalog owns both tables. Product holds the nullable foreign key. Categories can be shared so no cascade or orphan removal is configured. V2 grants the application SELECT and INSERT on categories. No update or delete grant was added. Existing products remain valid.

In CategoryFetchTests break at lazy.stream and service.list. Inspect Hibernate.isInitialized before touching category names. Expanding a proxy in the debugger can itself trigger SQL. A cold context with three distinct category IDs issued one product query then three category queries. Repeated IDs can reuse managed categories. Access after detachment without initialization can fail when open-in-view is disabled.

A query-specific entity graph requests category data for listing and detail. Hibernate emitted LEFT JOIN and retained uncategorized products. This to-one join preserves row counts. A collection fetch join can multiply rows and compromise pagination. EAGER specifies availability but does not guarantee a single query. A DTO projection could reduce selected columns, while batch fetching reduces round trips when access is conditional. Full pages can still need a count. SQL statement counts are measured, latency gains are untested.

## Catalog plan comparison

Unit 1.15 on 2026-12-31 used scripts/Compare-CatalogPlans.ps1 and scripts/catalog-plans.sql. PostgreSQL 17.11, 1 CPU, 512 MiB, tmpfs, parallel query disabled. V1 and V2 ran directly. Generated 100,000 listings with 10,000 distinct prices, ten products per price, 100 categories and 10% uncategorized. VACUUM ANALYZE preceded measurement. Each case had one warmup and five EXPLAIN (ANALYZE, BUFFERS, TIMING OFF) runs per phase. Ordered results matched.

|Query|Baseline median ms|Indexed median ms|Shared buffer hits before / after|
|---|---:|---:|---:|
|Price DESC, ID DESC, first 10|47.296|0.072|1012 / 15|
|Same, offset 90000|132.473|65.815|1012 / 90903|
|Count all IDs|4.217|6.278|1011 / 1011|
|Count price 9000 through 9099|6.783|0.147|1011 / 8|

All median shared reads were zero. Hits can revisit the same block. These are local execution times excluding planning, client transfer, JVM work and concurrent traffic. A single before/after run cannot establish a regression for the unchanged count plan.

```mermaid
flowchart LR
    A[Scan 100000 products] --> B[Hash left join] --> C[Top N sort] --> D[Limit 10]
    E[Backward price and ID index scan] --> F[Nested loop with cached category lookups] --> G[Limit 10]
```

A B-tree descends through ordered separator keys to leaf entries. Reversing traversal of (price,id) supplies both descending sort keys. ID first would primarily order by ID. The limit stopped the indexed first page at ten rows. The deep baseline used external merge sorting. The indexed deep page still skipped 90,000 entries. An ordered cursor can avoid this offset for sequential navigation.

For the selective count, 1,135 estimated versus 1,000 actual rows correspond to roughly 1% of the table. Both price and id are available in the index, allowing an index-only plan with visibility checks. Counting every row retained the sequential scan. The index occupied 3104 kB and adds write maintenance for inserts and price changes. Keep it experimental until representative workload, write costs and deployment locking are assessed. No index migration was applied.

## Unit 2.1 · Catalog connection baseline

```mermaid
sequenceDiagram
    participant W as Writer
    participant H as HikariCP
    participant R as Independent reader
    W->>H: Borrow A and flush price 10
    R->>H: Borrow B while A is retained
    H-->>R: Read committed price 1
    R->>H: Release B
    W->>H: Commit and release A
    R->>H: New transaction reads 10
```

ProductCommitIT observes the application pool directly. In the separate saturation test four logical handles were held without running expensive SQL. A single executor thread called getConnection and received SQLTransientConnectionException after 3020 ms. Closing the handles restored capacity. SELECT 1 succeeded and four connections were idle. No HTTP load, slow SQL or production sizing was simulated.

Debugger locations are observe and the reader callback. Compare writerPid with the inner pg_backend_pid(). Pausing all threads distorts timeout measurements. In an incident compare pending borrowers and acquisition latency with connection usage duration, PostgreSQL lock waits and traces of work inside transactions. Shorten transaction scope before considering more capacity. Recheck the combined budget across instances. Avoid holding every slot across nested independent transactions.

Practice scenarios generated for this project, with no company attribution. Explain low database CPU during checkout timeouts. Diagnose four outer transactions simultaneously requesting independent connections. Explain how to distinguish an idle pooled session from a leak. See [Spring transaction propagation](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/tx-propagation.html) and [HikariCP monitoring](https://github.com/brettwooldridge/HikariCP/wiki/MBean-%28JMX%29-Monitoring-and-Management).

## Unit 2.2 · Independent Inventory build

```mermaid
flowchart LR
    C[Catalog POM] --> A[product-service JAR]
    A --> P[(Catalog DB)]
    I[Inventory POM] --> B[inventory-service JAR]
```

Each service resolves its own parent and dependencies. No reactor build, shared entity or cross-service database access is needed. Both use the same Boot version today. Upgrades and releases can diverge, so compatibility checks will matter when a contract exists.

Catalog describes listings and prices. The proposed Inventory boundary owns availability and reservations keyed by SKU. A displayed quantity may be stale. A future reservation must decide availability at write time. On an Inventory outage, browsing can show availability unknown while checkout avoids promising stock. These are design goals. No network call exists today.

Debug InventoryServiceApplication.main on the main thread and inspect the context in InventoryServiceApplicationTests. Verify the application name and absence of a DataSource. Startup and normal JVM exit only establish bootstrap correctness.

Reading: [Microsoft Azure Architecture Center on microservice data ownership](https://learn.microsoft.com/en-us/azure/architecture/microservices/design/data-considerations). [Candidate-reported SDE2 inventory design discussion](https://leetcode.com/discuss/post/8512004/amazon-sde2-interview-experience-oa-phon-jhvj/) is anecdotal and does not establish senior interview frequency. ShopSphere practice prompts concern the final unit of stock and unavailable Inventory.

## Unit 2.3 completed 2026-12-31

Inventory owns stock by case-sensitive SKU without a Catalog foreign key. The postgres profile runs Flyway V1 as inventory_migrator. The inventory_app role has SELECT on stock. StockRepository.findAvailable uses JdbcTemplate and a bound primary-key lookup. Empty means unknown, zero means sold out, database errors propagate. A single statement reads a snapshot without reserving units. No HTTP or write path yet.

Inventory Maven verify passed the default offline bootstrap test. scripts/Verify-InventoryStock.ps1 passed StockRepositoryIT on disposable Podman PostgreSQL 17 including constraints and UPDATE privilege denial. No persistent database provisioned. Understanding unassessed. Historical checkpoint before the Phase 2 batch.

## Phase 2 through 2.22 · 2026-12-31

Completed 2.4–2.22 together by explicit request. [Phase 2 guide](PHASE2.md) records design, commands, test boundaries and open questions. Java 21, separate Maven services and disposable PostgreSQL 17 databases. Verify-InventoryStock.ps1 passed five tests including stale writes, monitor comparison, version checks, deadlock, conditional reservation and expiry. V2 grants column updates and holds access. Verify-Order.ps1 passed three tests including cold JVM replay, Catalog HTTP fixture and transition guards. Verify-Payment.ps1 passed three sandbox tests including lost response and duplicate callbacks. No persistent databases or live checkout deployment. Local buyer identity is simulated. Understanding unassessed. Stop before Phase 3. Next only on NEXT is 3.1, local KRaft profile.