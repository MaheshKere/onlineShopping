# ShopSphere learning roadmap

30 core study days plus 15 flexible days. Each day budgets 5–6 focused hours including discussion, research, tests and debugging. Estimates are planning allowances, not performance or mastery claims. Move unfinished work forward and give Saga extra time first. Every ID is a separate stop. 0.1 is conceptually covered and Units 1.1 through 1.15 have verified build, startup, PostgreSQL, Flyway V1, Product mapping, repository persistence, validated local POST, ProblemDetail responses, GET by ID, the Hibernate lifecycle, sorted pagination, dynamic filtering and category fetching with Flyway V2 plus an isolated index comparison. Phase 2 Unit 2.1 verified Catalog persistence and pool recovery. Unit 2.2 verified the standalone Inventory build. Unit 2.3 verified Inventory stock lookup. [Units 2.4 through 2.22](PHASE2.md) verified locally. Phase 3 is pending. See [progress](PROGRESS.md) for exceptions and assessment. Detailed mandatory exercises remain in [the specification](../MASTER_PROMPT.md).

Each row groups independent units by day and business need. Read each numbered item as objective and primary concept → expected artifact. P1 maximum depth, P2 detailed, P3 practical. Default effort per item is 75 minutes on four-item days, 100 minutes on three-item days and 150 minutes on two-item days. Dependencies start with the listed prerequisite then the previous item within that row. Reorder independent work as evidence warrants. Tests and verification accompany each implementation. Use mocks for absent downstream systems. Introduce access controls before exposing privileged actions.

## Phase 0 and Phase 1 · boundaries and catalog

|Day / need|Requires|Priority|Individual learning units|
|---|---|---|---|
|1 · trustworthy product listings|None|P1 for 0.1, P2 thereafter|0.1 Define business ownership → architecture and checkout diagrams · 1.1 Isolate Catalog build → minimal services/product-service Maven structure and compatible JDK check · 1.2 Understand Boot startup → entry point and context smoke test · 1.3 Connect private storage → PostgreSQL profile and connection check|
|2 · valid listings|1.3|P2|1.4 Evolve product schema → Flyway migration · 1.5 Map product identity and money → JPA entity · 1.6 Persist listings → repository test · 1.7 Accept product creation → protected local POST contract|
|3 · reliable reads and writes|1.7|P2|1.8 Reject invalid input → validation cases · 1.9 Standardize errors → ProblemDetail handler · 1.10 Retrieve a product → GET and missing case · 1.11 Observe entity lifecycle → persistence context, dirty checking and flush/commit trace|
|4 · efficient browsing|1.11|P2|1.12 Bound result size → sorted page · 1.13 Search and filter → dynamic predicate tests · 1.14 Trace category loading → lazy/eager SQL and N+1 reproduction · 1.15 Optimize lookup → index and plan comparison|

## Phase 2 · inventory, orders and payments

|Day / need|Requires|Priority|Individual learning units|
|---|---|---|---|
|5 · reliable stock|1.15|P1|2.1 Verify catalog persistence → integration baseline and HikariCP observations · 2.2 Separate stock authority → independent Inventory build · 2.3 Track stock by SKU → owned schema and lookup contract · 2.4 Reproduce overselling → PostgreSQL concurrency harness and transaction timeline|
|6 · last unit|2.4|P1|2.5 Test JVM locking across instances → synchronized comparison · 2.6 Detect conflicts → versioned update test · 2.7 Inspect lock waits → pessimistic and deadlock test · 2.8 Reserve conditionally → atomic update and 100-buyer comparison|
|7 · pending orders|2.8|P1|2.9 Release expired holds → expiry test · 2.10 Isolate order authority → Order build · 2.11 Protect transitions → persisted order state model · 2.12 Accept purchases → pending order with validated price snapshot|
|8 · duplicate submissions|2.12|P1|2.13 Reproduce retries → concurrent duplicate test · 2.14 Define request identity → scoped key and fingerprint · 2.15 Enforce uniqueness → durable response replay · 2.16 Recover interrupted attempts → restart and stale-state tests|
|9 · payment initiation|2.16|P1|2.17 Compare synchronous clients → tested catalog contract · 2.18 Separate payment authority → Payment build · 2.19 Model payment attempts → sandbox adapter and duplicate-charge tests|
|10 · payment uncertainty|2.19|P1|2.20 Lose provider response → timeout simulation · 2.21 Process callbacks → duplicate webhook test · 2.22 Reconcile unknown outcomes → provider status and recovery exercise|

## Phase 3 · events and distributed checkout

|Day / need|Requires|Priority|Individual learning units|
|---|---|---|---|
|11 · order events|2.22|P1|3.1 Inspect broker architecture → local KRaft profile · 3.2 Route orders → keyed topic experiment · 3.3 Publish events → producer acknowledgement test|
|12 · reliable processing|3.3|P1|3.4 Share consumption → partition assignment trace · 3.5 Understand offset timing → crash and delivery experiment · 3.6 Diagnose lag → slow consumer and rebalance measurements|
|13 · event compatibility|3.6|P1|3.7 Retry transient errors → retry topic exercise · 3.8 Isolate poison events → dead-letter replay · 3.9 Evolve schemas → consumer compatibility test|
|14 · reliable publication|3.9|P1|3.10 Reproduce dual writes → two failure timelines · 3.11 Couple order and event locally → outbox migration and rollback test · 3.12 Publish pending rows → polling and crash replay|
|15 · workflow consistency|3.12|P1|3.13 Prevent repeat effects → transactional inbox test · 3.14 Compare distributed commit and both Saga styles → checkout decision diagram · 3.15 Preserve workflow progress → durable state machine and restart test|
|16 · checkout recovery|3.15|P1|3.16 Coordinate reservation → correlated events · 3.17 Coordinate payment → confirmation and compensation paths · 3.18 Recover incomplete workflows → timeout and reconciliation suite with downstream doubles|

## Phase 4 · resilience, cache and access

|Day / need|Requires|Priority|Individual learning units|
|---|---|---|---|
|17 · slow dependencies|3.18|P1|4.1 Reproduce cascading failure → WireMock thread saturation · 4.2 Bound waiting → deadline tests · 4.3 Control retry storms → retry budget, backoff and jitter trace|
|18 · dependency isolation|4.3|P1|4.4 Detect slow calls → breaker transition test · 4.5 Isolate resources → bulkhead test · 4.6 Limit traffic → rejection policy · 4.7 Degrade safely → fallback tests|
|19 · popular products|1.15|P2|4.8 Measure repeated queries → uncached baseline · 4.9 Understand Redis storage → local profile and cache-aside lookup · 4.10 Prevent stale reads → invalidation tests · 4.11 Handle hot keys → stampede and outage exercise|
|20 · carts and coordination|4.11|P2|4.12 Isolate Cart → independent build · 4.13 Retain cart items → scoped storage tests · 4.14 Evaluate distributed locking → expired lease test · 4.15 Share limits → multi-instance rate test|
|21 · customer identity|1.7|P2|4.16 Establish identity → Keycloak OIDC registration and login profile · 4.17 Validate JWT → Spring filter trace · 4.18 Enforce roles and ownership → authorization tests|
|22 · protected entry|4.18|P2|4.19 Isolate gateway → independent routing build · 4.20 Protect internal calls → service credentials exercise · 4.21 Verify token lifecycle → expiry and rotation tests|

## Phase 5 · scale and operations

|Day / need|Requires|Priority|Individual learning units|
|---|---|---|---|
|23 · sudden demand|4.21|P1|5.1 Expose single-instance limits → saturation baseline · 5.2 Distribute traffic → balanced replicas · 5.3 Size database access → HikariCP connection budget|
|24 · flash sales|5.3|P1|5.4 Distinguish six million-scale cases → capacity worksheet · 5.5 Locate first bottleneck → scaling sensitivity table · 5.6 Protect checkout → backpressure, shedding and degradation exercise|
|25 · repeatable deployment|5.3|P2|5.7 Package a service → Podman Dockerfile and network check · 5.8 Schedule workloads → Kubernetes deployment with configuration and secrets · 5.9 Route traffic → Service and Ingress · 5.10 Control readiness → probes and resource limits|
|26 · safe releases|5.10|P3|5.11 Scale pods → autoscaling exercise · 5.12 Parameterize rollout → Helm chart · 5.13 Automate verification → build, tests and scans pipeline · 5.14 Release safely → smoke and rollback exercise|
|27 · diagnose incidents|3.18|P1|5.15 Follow requests → correlated logs and traces · 5.16 Monitor saturation → Prometheus and Grafana dashboard · 5.17 Investigate simulated latency → JVM, Kafka and database evidence and RCA|
|28 · measurable performance|5.16|P1|5.18 Establish safe load → local k6 or Gatling baseline · 5.19 Locate saturation → stress and spike measurements · 5.20 Validate optimization → before/after p95 and p99 report|
|29 · defend system design|5.20|P1|5.21 Evaluate HLD → capacity, event flows, scaling and recovery alternatives · 5.22 Evaluate LLD → state and schema review · 5.23 Defend decisions → design mock|
|30 · readiness|5.23|P1|5.24 Assess Java, concurrency, Spring, JPA and SQL → evidence notes · 5.25 Assess services, Kafka, transactions, resilience and security → scenario scores · 5.26 Assess design and troubleshooting → personalized revision plan|

## Phase 6 · flexible allocation, not a release deadline

Each day below suggests two separate sessions. Split further if the artifact needs more than one concept. Advance Saga recovery work into this buffer first.

|Day / need|Requires|Priority|Individual learning units|
|---|---|---|---|
|31 · customer updates|3.18|P2|6.1 Isolate Notification → build · 6.2 Deliver once per intent → email sandbox test|
|32 · fulfillment|3.18|P1|6.3 Isolate Shipping → build · 6.4 Initiate shipment → tracking event and integrated Saga test with 6.2|
|33 · promotions|2.12|P2|6.5 Isolate Coupon → build · 6.6 Apply eligibility → discount strategy tests|
|34 · after-sales|6.4|P1|6.7 Validate cancellation → transition tests · 6.8 Recover refunds → sandbox reconciliation|
|35 · storefront|4.21|P3|6.9 Display catalog → React TypeScript view · 6.10 Connect cart → customer journey test with 4.13|
|36 · cloud options|5.21|P3|6.11 Map AWS networking → topology · 6.12 Compare managed services → cost and recovery plan|
|37 · advanced Kafka|3.13|P1|6.13 Trace transaction limits → replay lab · 6.14 Evaluate CDC → Debezium comparison|
|38 · distributed recovery|6.4|P1|6.15 Recover failed compensation → runbook · 6.16 Verify late events → Saga failure matrix|
|39 · concurrency|2.8|P1|6.17 Compare executors → saturation tests · 6.18 Evaluate virtual threads → pool measurements|
|40 · memory|5.17|P2|6.19 Diagnose leak → heap analysis · 6.20 Interpret GC → JFR investigation|
|41 · extensibility|6.6|P2|6.21 Review SOLID → pattern comparison · 6.22 Refactor a justified seam → regression tests|
|42 · optional tuning depth|5.20|P2|6.23 Compare pagination → SQL plans · 6.24 Optimize throughput → measured retest|
|43 · incident leadership|5.17|P1|6.25 Run simulated outage → RCA · 6.26 Communicate impact → stakeholder exercise|
|44 · leadership|5.26|P2|6.27 Challenge a design → review exercise · 6.28 Practice technical disagreement → scored mock|
|45 · retention|5.26|P1|6.29 Recheck evidenced gaps → revised scores · 6.30 Review outstanding requirements → prioritized carryover|

## Mandatory resilience experiments

All rows are pending, P1. Follow the [per-experiment procedure](../MASTER_PROMPT.md#mandatory-practical-resilience-experiments) for every row. Numbers identify requirements, not execution order. Read in roadmap order. Plain unit IDs embed the exercise in its existing objective. Lettered IDs are separate stops immediately after their base unit in suffix order, before the following original unit. Each depends on its base and preceding suffix. Allow 45–75 minutes per exercise, included in the host estimate where possible. Use the flexible buffer and overflow for extra time. Never batch experiments to fit a day.

|Unit|Experiment and business risk|Required comparison and observable evidence|
|---|---|---|
|3.10 → 3.12 → 3.13|16 · Kafka unavailable while accepting orders|Stop the isolated broker during publication. Compare direct publish with durable outbox recovery after restart. Replay a duplicate through the inbox. Trace order ID, acknowledgements, oldest unpublished age, offsets and business effect count.|
|4.1|5 · Cascading checkout failures|Propagate downstream slowness across two caller hops. Revisit with 4.2 deadlines. Track latency and failures at each hop and health of an unrelated route.|
|4.1a|6 · Request workers exhausted|Use a small bounded servlet pool and blocked dependency. Compare saturation with bounded admission and rejection. Measure busy workers, waiting requests and response times.|
|4.1b|7 · Database connections exhausted|Hold a tiny HikariCP pool busy in isolation. Compare long holds with short transactions and bounded acquisition. Observe active, pending, acquisition timeouts and database sessions independently of servlet saturation.|
|4.2|2 · Checkout waits 30 seconds|Delay a sandbox response exactly 30 seconds. Compare waiting with a deadline. Record caller duration and late provider outcome separately.|
|4.2a|4a · Connection refused|Call a controlled closed local port. Compare repeated failed attempts with bounded fail-fast handling. Capture exception, attempt count and elapsed time.|
|4.2b|4b · Network timeout|Silently drop connection attempts on an isolated test network. Compare bounded baseline with shorter connect timeout and overall deadline. Distinguish missing handshake from refusal and from the delayed HTTP response in 4.2.|
|4.3|3 · Intermittent HTTP 500|Replay a deterministic error sequence on a safe read. Compare no retries with capped backoff and jitter. Count attempts, final errors and tail latency.|
|4.3a|12 · Retry amplification|Fail a leaf in a multi-service call chain. Contrast nested retries with one retry owner and budget. Compare predicted attempt multiplication with counted leaf calls per customer request.|
|4.3b|1 · Complete downstream outage|Stop an actual local downstream service process while its caller stays up. Record connection errors and caller load. Repeat with the breaker in 4.4. Restore the service and save the restart procedure for 4.4b.|
|4.4|8 · Repeated calls to unavailable service|Implement Resilience4j Circuit Breaker on the caller. Compare remote attempts, short-circuited calls and latency with the same outage.|
|4.4a|9 · Breaker lifecycle|Drive CLOSED → OPEN → HALF_OPEN → CLOSED and a failed probe back to OPEN. Record window, thresholds, wait duration, probe permits and state events.|
|4.4b|10 · Recovery after restart|Repeat the outage, restart only the downstream and leave the caller running. Compare downstream readiness time with first permitted probe and restored traffic.|
|4.4c|11 · Retry and breaker order|Compare an unprotected call, Retry wrapping Circuit Breaker and the reverse with identical failures. Trace attempts vs logical calls, recorded failures and opening time. Exclude rejected calls from retriable errors.|
|4.5|13 · Unrelated features stall|Compare shared capacity with a Resilience4j bulkhead for the slow dependency. Measure permits, rejections and healthy route p95.|
|4.11|17 · Redis outage under high traffic|Replay a safe local hot-product workload with Redis down. Compare uncontrolled database fallback with bounded fallback and request coalescing. Observe cache errors, SQL rate and pool pressure.|
|4.15|14 · Clients bypass per-instance quotas|Distribute one identity's requests across two instances. Compare local counters with an atomic shared Redis limit. Verify aggregate admissions, HTTP 429 counts and store failure policy.|
|5.4a|18 · Gateway outage|After 4.19 and 5.2, stop the only gateway, then repeat against one of two health-routed replicas. Compare external errors and failover time with healthy backends. Preserve authentication.|
|5.10a|15 · Different breaker states across pods|Using 4.4 and Kubernetes replicas, skew failures toward one caller pod. Compare disabled and per-pod breakers. Chart each pod's state, probes and total downstream calls.|
|5.10b|19 · Pod exits during order processing|Terminate an isolated consumer pod between local commit and offset commit. Compare abrupt loss with graceful drain and durable deduplication. Verify restart, redelivery and final order effects.|
|5.16|20 · Operators cannot see degradation|Replay a breaker outage before and after instrumenting the protected path. Trace Actuator metrics through Prometheus scrapes to Grafana panels. Compare detection time, state, rejected calls, saturation and recovery with correlated logs. Monitoring detects issues and does not itself prevent failure.|

For early exercises collect local logs and counters without requiring the full monitoring stack. In 5.16 correlate HTTP latency, retries and pool saturation separately from Kafka publication backlog, consumer lag and replay outcomes. Reset isolated fixtures between units. Never leave a service intentionally down across checkpoints.

## Separate overflow backlog

Pull into buffer when possible. Retain beyond day 45 until verified. Each item gets its own unit before execution.

- **Customer journeys** after identity and catalog, P2, roughly 1–3 hours each. Wishlist, address book, reviews, history, tracking views and integrated checkout UI.
- **Administration** after owning service and authorization, P2, 1–3 hours each. Product editing and retirement, categories, price changes, stock adjustments, promotions, order and refund operations, reporting projections and audit views.
- **Release readiness** per service, P1, 1–3 hours per check. Repeat independent packaging, migrations, health, monitoring, versioning, contract, security and recovery checks before calling it deployable.
- **Depth** after each corresponding module, 1–2 hours per scenario or exercise. Track remaining Prompt 2 cases, Java and SQL practice, design exercises, complete Saga failure coverage, advanced operations and the growing 200-question target. Optional extra labs may move later without dropping required coverage.
