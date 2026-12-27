$ErrorActionPreference = 'Stop'
$key = Join-Path $env:LOCALAPPDATA 'shopsphere-catalog-pg17.xml'
$previous = $env:CATALOG_DB_PASSWORD
try {
    $env:CATALOG_DB_PASSWORD = (Import-Clixml $key).GetNetworkCredential().Password
    mvn -f "$PSScriptRoot/../services/product-service/pom.xml" spring-boot:run '-Dspring-boot.run.profiles=dev'
    if ($LASTEXITCODE) { throw 'Catalog dev startup failed' }
} finally {
    $env:CATALOG_DB_PASSWORD = $previous
}
