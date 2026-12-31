# ShopSphere · handoff after Phase 2, Unit 2.22

Mahesh has 12 years of Java experience including telecom microservices. Goal is senior, lead and solution architect reasoning through a practical shopping system. Codex implements one unit per explicit NEXT. Do not infer professional incidents or mastery.

Unit 1.1 separated Catalog's Maven build for independent versioning without a root build. services/product-service/pom.xml uses com.shopsphere:product-service:0.1.0-SNAPSHOT, Spring Boot parent 3.5.16, empty relativePath and java.version 21. Unit 1.2 added the core starter, test starter and Boot Maven plugin. ProductServiceApplication.main calls SpringApplication.run in com.shopsphere.product. Maven 3.9.16 now uses Oracle Java 21.0.12.1. One @SpringBootTest invoking main verified an active context and one application bean. The executable JAR failed before refresh with a missing required config file (exit 1), then started normally (exit 0). No web server or APIs. Unit 1.3 verified PostgreSQL 17 on loopback port 55432 via scripts/Verify-CatalogDatabase.ps1. Maven verify passed both tests, zero skips. Default profile has no DataSource. The postgres profile uses JDBC and HikariCP (max 4). Verified catalog_app on catalog without superuser, database creation, role creation or postgres database CONNECT rights. Unit 1.4 on 2026-12-26 applied V1__create_products.sql as catalog_migrator. Two Maven verification runs passed all six tests. One successful history row, zero remaining products. Verified restricted application role, zero price, duplicate SKU rejection and invalid prices. Podman and Catalog running. Use scripts/Verify-CatalogDatabase.ps1 for both credentials. Review why successful startup alone cannot prove HTTP readiness.

Target independent Spring Boot services from day one. Product Catalog owns current listings, Inventory owns reservations, Order owns purchase snapshots and progress, Payment owns sandbox attempts. Proposed flow validates price, records pending order, reserves stock, processes payment, confirms order, initiates shipping and sends notification. Kafka events such as OrderCreated and InventoryReserved are proposed. Discuss stale prices, missing emails and uncertain payment outcomes. No final Saga style selected.

## Original diagnostic questions awaiting answers

1. A page combines product details, reviews and stock. Stock takes three seconds and the page budget is 400 ms. What communication design would you choose and what should the shopper see?
2. Two Inventory instances handle 100 buyers for one remaining unit. What operation decides who wins and how would you prove correctness under concurrency?
3. Checkout timed out. A retry and a deliberate second identical purchase both arrive. How would the server distinguish them across pods and restarts?
4. A provider reports a successful charge after the reservation expired and Order restarted. What evidence would you inspect and how would you decide the final outcome?
5. Scaling from 5 to 50 pods doubles p99 latency while CPU stays at 20%. What would you measure first and how would you test your hypothesis?

No answers assessed or gaps inferred. Next only on NEXT — Phase 3 Unit 3.1, local KRaft profile.
 
Unit 1.4 follow-up. Run-CatalogDev.ps1 verified dev plus postgres startup with SELECT 1 and no migration role. CatalogDatabaseTests now uses dev. All six tests passed. Default remains database independent.

Unit 1.5 verified Product field mapping, Long IDENTITY and BigDecimal via EntityManager. All 12 tests passed with Verify-CatalogDatabase.ps1, zero product rows after rollback. Dev launcher verified with CATALOG_DB_PASSWORD. Hibernate validates Flyway V1. Standalone connectivity test bypasses schema validation for first setup. Review flush versus commit and why clear precedes find.

Unit 1.6 completed. ProductRepository exposes save, findById and exact findBySku via Spring Data Repository. Verify-CatalogDatabase.ps1 passed 15 tests including three repository tests on PostgreSQL. Observed INSERT, SELECT by ID and SKU, missing case variant, managed merge copy and duplicate SKU SQLSTATE 23505. No matching test rows after rollback. Cross-transaction visibility and concurrent writes untested. Review why save returns an entity. HTTP added in 1.7.

Unit 1.7 verified 19 tests. Dev serves POST /api/products via loopback Tomcat with a separate CATALOG_WRITE_TOKEN in ignored .env. Default stays offline. Fixed default startup failure by scoping ProductService to postgres. Real HTTP verified 401 and authenticated 400. MockMvc plus PostgreSQL verified 201, Location and 409 under test rollback. A committed live POST was not attempted. Server stopped. Revisit transaction boundaries and duplicate races. GET pending.

Unit 1.8 verified Jakarta validation on CreateProduct before controller execution. Verify-CatalogDatabase.ps1 passed 30 tests including 15 HTTP checks. Authenticated invalid fields and malformed JSON produce 400. Missing authentication produces 401 first. MockMvc covers Unicode boundaries and exact monetary values. No matching test rows remained. Field errors are internal until Unit 1.9. Review filter versus MVC argument resolution.

Unit 1.9 completed. Verify-CatalogDatabase.ps1 passed 32 tests including 17 HTTP checks after fixing handler priority. Live HTTP checked 401 and validated 400. MockMvc covered 409, malformed JSON and default 415. Other integrity failures map to a generic 500, not exercised. Review the filter versus MVC boundary and advice order.

Unit 1.10 verified GET /api/products/{id} without the local write token. Shared ProductResponse, read-only service and ProductNotFoundException advice. All 38 tests passed including 23 HTTP tests. Live JAR checked 200 for ID 67, 400 for zero and 404 for a missing positive ID. One existing row preserved. Verification server stopped. Review why missing rows and database failures differ.

Unit 1.11 completed. Product.changePrice shares validation with construction. 41 regular tests and one separate ProductCommitIT passed. Repeated finds shared identity until detach. Removal rolled back before DELETE. Same-transaction JDBC saw 1.00 then 2.50 after flush, rollback left no test row. Disposable PostgreSQL reader saw 1.00 during the writer transaction and 10.00 after commit. No update API. Review first-level caching, dirty checking and visibility. Understanding unassessed.

Unit 1.12 completed. GET /api/products uses a bounded zero-based PageRequest with approved sort fields and ID tie-breaking. Verified 52 regular tests and isolated ProductCommitIT. Observed SQL count on full pages and no count on a short first page. No scale benchmark. Discuss offset drift and Page versus Slice. Understanding unassessed.

Unit 1.13 completed. ProductFilter builds a JPA Specification for name and inclusive minPrice/maxPrice. Tests passed for 61 regular cases and separate ProductCommitIT. PostgreSQL SQL traces confirmed matching predicates for content and count. No query plan benchmark. Review wildcard escaping and filtering before pagination. Understanding unassessed.

Unit 1.14 complete. Flyway V2 added optional Catalog categories. Product.category is lazy. EntityGraph on findAll and findById produced LEFT JOIN. Three products with distinct categories required four SELECTs with lazy access versus one joined short page, two statements for a full page including count. Verified 64 regular tests and isolated ProductCommitIT. Two original products remain uncategorized and zero categories remain after rollback. Optional categoryId on POST. No performance benchmark. Understanding unassessed.

Unit 1.15 completed 2026-12-31. Compare-CatalogPlans.ps1 verified equal results on 100k synthetic rows with and without a (price,id) B-tree. Five warm runs per case. First-page median 47.296 to 0.072 ms. Unfiltered count kept a sequential scan. Deep offset still traversed 90,010 entries. Test container removed. No V3 or live index. Regular suite passed 64 tests. Review selectivity, LIMIT and why total latency needs separate measurement. Understanding unassessed.

2026-12-31 Unit 2.1 verified. Regular Maven suite 64 passed. Two ProductCommitIT tests passed in temporary PostgreSQL. ProductService create and read confirmed persisted SKU. Active 0/1/2/1/0 across service completion, writer, REQUIRES_NEW reader with distinct backend PID, resumed writer and final read. Four occupied slots plus one waiting borrower, timeout after 3020 ms, then SELECT 1 and zero active. Temporary database removed. No pool tuning or Inventory code. Review transaction ownership and pool waits. No assessment rating inferred.

Unit 2.2 completed 2026-12-31. Inventory is a standalone Spring Boot 3.5.16 Java 21 Maven application under services/inventory-service. Offline verify passed one smoke test, JAR launched and exited 0. No Catalog dependency, web listener, storage or deployment. Inventory will own stock and reservations by SKU. Assessment declined, no gaps inferred. Next only on NEXT.

## Unit 2.3 completed 2026-12-31

Inventory owns stock by case-sensitive SKU without a Catalog foreign key. The postgres profile runs Flyway V1 as inventory_migrator. The inventory_app role has SELECT on stock. StockRepository.findAvailable uses JdbcTemplate and a bound primary-key lookup. Empty means unknown, zero means sold out, database errors propagate. A single statement reads a snapshot without reserving units. No HTTP or write path yet.

Inventory Maven verify passed the default offline bootstrap test. scripts/Verify-InventoryStock.ps1 passed StockRepositoryIT on disposable Podman PostgreSQL 17 including constraints and UPDATE privilege denial. No persistent database provisioned. Understanding unassessed. Historical checkpoint before the Phase 2 batch.

## Phase 2 through 2.22 · 2026-12-31

Completed 2.4–2.22 together by explicit request. [Phase 2 guide](PHASE2.md) records design, commands, test boundaries and open questions. Java 21, separate Maven services and disposable PostgreSQL 17 databases. Verify-InventoryStock.ps1 passed five tests including stale writes, monitor comparison, version checks, deadlock, conditional reservation and expiry. V2 grants column updates and holds access. Verify-Order.ps1 passed three tests including cold JVM replay, Catalog HTTP fixture and transition guards. Verify-Payment.ps1 passed three sandbox tests including lost response and duplicate callbacks. No persistent databases or live checkout deployment. Local buyer identity is simulated. Understanding unassessed. Stop before Phase 3. Next only on NEXT is 3.1, local KRaft profile.