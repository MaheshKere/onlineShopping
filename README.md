# ShopSphere

A Java e-commerce learning project covering discovery, cart, checkout, payments, fulfillment and administration. Product Catalog and Inventory have independent Maven builds.

[Requirements](MASTER_PROMPT.md) · [Architecture and checkout](docs/ARCHITECTURE.md) · [Roadmap](docs/ROADMAP.md) · [Progress](docs/PROGRESS.md) · [Handoff](docs/CHATGPT_CONTEXT.md) · [Working rules](AGENTS.md)

## Local prerequisites

Windows PowerShell, Maven, Git and a compatible JDK. Target Java 21 and Spring Boot, then PostgreSQL with Flyway through Podman. Later introduce Kafka, Redis, Keycloak, React/TypeScript and deployment tooling as needed. Build defaults come from Spring Boot parent 3.5.16.

Inspect locally from the project root.

```powershell
java -version
javac -version
mvn -version
git --version
podman --version
node --version
```

## Build Product Catalog independently

Use JDK 21 for both Maven and java. From the repository root run

```powershell
mvn -version
mvn -f services/product-service/pom.xml verify
java -jar services/product-service/target/product-service-0.1.0-SNAPSHOT.jar
$LASTEXITCODE
```

Without CATALOG_DB_PASSWORD expect skipped database and migration checks, six passing Product tests and one passing context test, a Started ProductServiceApplication log and exit 0. Default startup leaves HTTP disabled. See [startup and debugging](docs/ARCHITECTURE.md#catalog-startup).

## Local PostgreSQL check

Start the Podman VM if stopped. From Windows PowerShell at the repository root run

```powershell
podman machine start
.\scripts\Verify-CatalogDatabase.ps1
podman stop shopsphere-catalog-pg17
```

Expect 64 passing tests and zero skips. The script creates or starts a dedicated PostgreSQL 17 Alpine container on 127.0.0.1:55432. Keep its named data volume, Podman admin secret and Windows user-encrypted credential in %LOCALAPPDATA%\shopsphere-catalog-pg17.xml together. It supplies CATALOG_DB_PASSWORD during Maven verification and restores the previous value afterward. The database remains running until stopped. Use the same Windows account for subsequent runs.

The verification script also provisions catalog_migrator with its own Windows-encrypted credential in %LOCALAPPDATA%\shopsphere-catalog-pg17-migrator.xml. It supplies CATALOG_MIGRATION_PASSWORD for Maven and restores the previous value. ProductMigrationTests enables postgres and migrate together, applying pending Flyway SQL to the persistent local Catalog database. Ordinary postgres startup leaves migrations off. Run the script for full verification. Omit the stop command while debugging.

## Development profile

With Catalog PostgreSQL running after setup, run `.\scripts\Run-CatalogDev.ps1` from the root. For IntelliJ set Active profiles to dev and use the repository root or service directory as the working directory. Dev reads CATALOG_DB_PASSWORD from the Git-ignored services/product-service/.env file (plaintext). Remove stale run configuration variables because they take precedence. The launcher falls back to the Windows-encrypted credential when both the variable and file are absent. Use Verify-CatalogDatabase.ps1 for the full test suite. The dev group includes postgres and checks connectivity with SELECT 1. Flyway remains disabled. Dev keeps Tomcat running on 127.0.0.1:8080. Stop it with Ctrl+C.

## Create a local listing

Run the verification script first to apply migrations and leave PostgreSQL running. Dev requires a separate random CATALOG_WRITE_TOKEN in services/product-service/.env. The current workspace already has one. On a fresh Windows checkout generate it once before launching dev.

```powershell
$file = 'services/product-service/.env'
if (!(Test-Path $file) -or !(Select-String -Quiet -Path $file -Pattern '^CATALOG_WRITE_TOKEN=')) {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    Add-Content -Encoding ASCII $file ("`nCATALOG_WRITE_TOKEN=" + [Convert]::ToBase64String($bytes))
}
```

Run .\scripts\Run-CatalogDev.ps1 from the root. In another PowerShell window the following request commits a real listing. Keep the token private.

```powershell
$token = ((Get-Content services/product-service/.env | Where-Object { $_ -match '^CATALOG_WRITE_TOKEN=' }) -split '=', 2)[1]
Invoke-WebRequest -UseBasicParsing -Method Post -Uri http://127.0.0.1:8080/api/products -ContentType application/json -Headers @{Authorization="Bearer $token"} -Body '{"sku":"DEMO-101","name":"Desk lamp","price":899.50,"currency":"INR"}'
```

Expect 201 with generated id, the listing and Location /api/products/{id}. GET that Location without a token to read the listing. Repeating the SKU returns 409. Invalid product fields return 400 and missing or incorrect credentials return 401. This shared token is for local use only.

POST validation requires a nonblank SKU (up to 64 Unicode code points, no surrounding whitespace), a nonblank name (up to 200 code points), a price from 0 to 9999999999.99 with no fractional cents and three uppercase ASCII currency letters. Currency checks format only. An authenticated request with price 19.901 returns 400. Price 19.900 is accepted.

## Catalog errors

Use Accept: */* for both success and error responses. Branch on status and type, since human-readable messages may vary. Types use the prefix urn:shopsphere:catalog: followed by authentication-required (401), unreadable-body (400), validation-failed (400), duplicate-sku (409) or storage-error (500 for other integrity failures). Validation adds an errors array with field and message for each constraint violation. Spring handles other standard MVC errors such as 415.

## Read one listing

With dev running, use Invoke-RestMethod http://127.0.0.1:8080/api/products/67 and substitute an existing ID from the POST Location header. The local GET returns 200 with id, sku, name, price and currency. Invalid IDs yield 400. A missing positive ID yields 404 with type urn:shopsphere:catalog:product-not-found. POST still requires the bearer token.

## Trace flush and commit

With Podman running, use a temporary PowerShell session from the repository root.

```powershell
$env:SPRING_JPA_SHOW_SQL='true'
.\scripts\Verify-CatalogDatabase.ps1
.\scripts\Verify-CatalogCommit.ps1
```

The first command script runs the regular suite with rollback. The second runs both ProductCommitIT tests separately against a disposable PostgreSQL 17 database on a random loopback port. It uses temporary credentials and stops its own container on exit. See [the transaction trace](docs/ARCHITECTURE.md#product-lifecycle).

## Browse products

Run .\scripts\Run-CatalogDev.ps1 and use another PowerShell terminal.

```powershell
Invoke-RestMethod 'http://127.0.0.1:8080/api/products?page=0&size=20&sort=price&direction=desc'
```

GET requires no write token. Defaults are page 0, size 20, sort id and direction asc. Allowed page indices are 0 through 10000, sizes 1 through 100, sort fields id, sku, name or price and directions asc or desc. Invalid values return 400. Ties follow ID in the same direction. Price uses the stored amount without currency conversion. The response contains items, page, size, totalElements, totalPages and hasNext. Totals describe the dataset even if it extends beyond the page cap.

## Filter the catalog

```powershell
Invoke-RestMethod 'http://127.0.0.1:8080/api/products?name=Samsung&minPrice=20000&maxPrice=80000&page=0&size=20&sort=price'
```

All filters are optional and combined with AND. Name is a trimmed case-insensitive substring up to 200 code points. Blank names omit the filter. URL-encode search terms. Percent and underscore match literally. Price limits are inclusive from 0 to 9999999999.99 with no fractional cents or currency conversion. Reversed ranges return 400. No matches return 200 with empty items.

## Categories and fetch verification

Run .\scripts\Verify-CatalogDatabase.ps1 before starting dev to apply V2. Product POST accepts optional categoryId for an existing Catalog category. Unknown IDs produce 400 with type urn:shopsphere:catalog:unknown-category. POST and both GET responses include category as an object with id and name, or null. No categories are seeded and there is no category administration endpoint.

Set $env:SPRING_JPA_SHOW_SQL='true' for the verification script to inspect CategoryFetchTests. It inserts three distinct categories and products inside a rolled-back transaction. Hibernate statistics are enabled only for the fetch test context.

## Compare Catalog plans

With Podman running, execute `.\scripts\Compare-CatalogPlans.ps1` from the root. It runs the pinned V1 and V2 SQL in a temporary PostgreSQL 17 container without a published port. It checks result equality, prints timings and plan nodes, and stops the container on exit. See [measurements](docs/ARCHITECTURE.md#catalog-plan-comparison).

## Catalog connection baseline

Run .\scripts\Verify-CatalogDatabase.ps1 for 64 regular tests and .\scripts\Verify-CatalogCommit.ps1 for two isolated tests. Look for Catalog pool in the second run. The fifth checkout is deliberately held up for about three seconds. The expected exception is asserted inside the test. No extra database, management port or permanent pool configuration is needed.

## Inventory bootstrap

Build from the repository root with Java 21. No running Catalog, Podman, database or environment file is needed.

```powershell
mvn -f services/inventory-service/pom.xml verify
java -jar services/inventory-service/target/inventory-service-0.1.0-SNAPSHOT.jar
```

Expect one passing smoke test and normal exit after startup. In IntelliJ load services/inventory-service/pom.xml as a Maven project and run InventoryServiceApplication without a profile. There is no stock endpoint yet.
