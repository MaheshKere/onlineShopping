# ShopSphere · handoff after Phase 1, Unit 1.5

Mahesh has 12 years of Java experience including telecom microservices. Goal is senior, lead and solution architect reasoning through a practical shopping system. Codex implements one unit per explicit NEXT. Do not infer professional incidents or mastery.

Unit 1.1 separated Catalog's Maven build for independent versioning without a root build. services/product-service/pom.xml uses com.shopsphere:product-service:0.1.0-SNAPSHOT, Spring Boot parent 3.5.16, empty relativePath and java.version 21. Unit 1.2 added the core starter, test starter and Boot Maven plugin. ProductServiceApplication.main calls SpringApplication.run in com.shopsphere.product. Maven 3.9.16 now uses Oracle Java 21.0.12.1. One @SpringBootTest invoking main verified an active context and one application bean. The executable JAR failed before refresh with a missing required config file (exit 1), then started normally (exit 0). No web server or APIs. Unit 1.3 verified PostgreSQL 17 on loopback port 55432 via scripts/Verify-CatalogDatabase.ps1. Maven verify passed both tests, zero skips. Default profile has no DataSource. The postgres profile uses JDBC and HikariCP (max 4). Verified catalog_app on catalog without superuser, database creation, role creation or postgres database CONNECT rights. Unit 1.4 on 2026-12-26 applied V1__create_products.sql as catalog_migrator. Two Maven verification runs passed all six tests. One successful history row, zero remaining products. Verified restricted application role, zero price, duplicate SKU rejection and invalid prices. Podman and Catalog running. Use scripts/Verify-CatalogDatabase.ps1 for both credentials. Review why successful startup alone cannot prove HTTP readiness.

Target independent Spring Boot services from day one. Product Catalog owns current listings, Inventory owns reservations, Order owns purchase snapshots and progress, Payment owns sandbox attempts. Proposed flow validates price, records pending order, reserves stock, processes payment, confirms order, initiates shipping and sends notification. Kafka events such as OrderCreated and InventoryReserved are proposed. Discuss stale prices, missing emails and uncertain payment outcomes. No final Saga style selected.

## Original diagnostic questions awaiting answers

1. A page combines product details, reviews and stock. Stock takes three seconds and the page budget is 400 ms. What communication design would you choose and what should the shopper see?
2. Two Inventory instances handle 100 buyers for one remaining unit. What operation decides who wins and how would you prove correctness under concurrency?
3. Checkout timed out. A retry and a deliberate second identical purchase both arrive. How would the server distinguish them across pods and restarts?
4. A provider reports a successful charge after the reservation expired and Order restarted. What evidence would you inspect and how would you decide the final outcome?
5. Scaling from 5 to 50 pods doubles p99 latency while CPU stays at 20%. What would you measure first and how would you test your hypothesis?

No answers assessed or gaps inferred. Next only on NEXT — 1.6, Spring Data repository and persistence test.
 
Unit 1.4 follow-up. Run-CatalogDev.ps1 verified dev plus postgres startup with SELECT 1 and no migration role. CatalogDatabaseTests now uses dev. All six tests passed. Default remains database independent.

Unit 1.5 verified Product field mapping, Long IDENTITY and BigDecimal via EntityManager. All 12 tests passed with Verify-CatalogDatabase.ps1, zero product rows after rollback. Dev launcher verified with CATALOG_DB_PASSWORD. Hibernate validates Flyway V1. Standalone connectivity test bypasses schema validation for first setup. Review flush versus commit and why clear precedes find. No repository yet.
