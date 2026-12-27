# Progress · 2026-12-27

Phase 1 · Unit 1.5 completed. Previous unit 1.4. Assessment unanswered, understanding unassessed. Await NEXT.

|Status|Evidence|
|---|---|
|Conceptually covered|Actors, ownership, checkout sequence, consistency, failures and scaling in [architecture](ARCHITECTURE.md). Understanding unassessed.|
|Implemented and verified|Product Catalog standalone Maven build. Maven 3.9.16 on JetBrains Java 25.0.3, offline verify passed with release 21. JAR inspected, package-info.class major 65. Unit 1.2 verified on Oracle JDK 21.0.12.1 with Maven 3.9.16. One context test passed. Mockito dynamic agent warning during testing. Missing required config exited 1, then normal JAR startup took 1.289 s and exited 0. Unit 1.3 verified PostgreSQL 17 on loopback port 55432 via scripts/Verify-CatalogDatabase.ps1. Maven verify passed both tests, zero skips. Default profile has no DataSource. The postgres profile uses JDBC and HikariCP (max 4). Verified catalog_app on catalog without superuser, database creation, role creation or postgres database CONNECT rights. Unit 1.4 on 2026-12-26 applied V1__create_products.sql as catalog_migrator. Two Maven verification runs passed all six tests. One successful history row, zero remaining products. Verified restricted application role, zero price, duplicate SKU rejection and invalid prices. Podman and Catalog running. Use scripts/Verify-CatalogDatabase.ps1 for both credentials.|
|Implemented but unverified|None.|
|Skipped by user|None.|
|Pending|Five responses and future units. HTTP and repository pending.|
|Blocked|None for startup. Maven now uses Java 21. IntelliJ SDK not rechecked.

Historical environment at Unit 1.1 — Initial tree contained MASTER_PROMPT.md and .idea metadata only. Git 2.55.0.windows.5 initially reported no repository. Final status showed master with no commits and untracked documentation and IDE files. Windows 11 25H2 build 26200 x64, Intel Core Ultra 7 155H (reported plan said Ultra 5 225H), 16,660,357,120 bytes visible RAM. CIM access denied, ComputerInfo succeeded. Oracle Java and javac 17.0.12, Maven 3.9.16 using JDK 17, IntelliJ project SDK 17. Java 21 not seen on PATH or in checked JDK locations. Podman CLI 6.0.2, Node.js 24.13.0. Docker absent from PATH. WSL, container engine readiness and PostgreSQL runtime unverified. No environment changes.

[Assessment](CHATGPT_CONTEXT.md) remains optional. No evidenced gaps. Next only on NEXT — Unit 1.6, Spring Data repository and persistence test.
 
Unit 1.4 follow-up. Run-CatalogDev.ps1 verified dev plus postgres startup with SELECT 1 and no migration role. CatalogDatabaseTests now uses dev. All six tests passed. Default remains database independent.

Unit 1.5 verified Product field mapping, Long IDENTITY and BigDecimal via EntityManager. All 12 tests passed with Verify-CatalogDatabase.ps1, zero product rows after rollback. Dev launcher verified with CATALOG_DB_PASSWORD. Hibernate validates Flyway V1. Standalone connectivity test bypasses schema validation for first setup. Review flush versus commit and why clear precedes find. No repository yet.
