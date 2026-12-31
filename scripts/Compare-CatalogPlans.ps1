$ErrorActionPreference = 'Stop'
$migrations = Join-Path $PSScriptRoot '../services/product-service/src/main/resources/db/migration'
$oldPassword = $env:POSTGRES_PASSWORD
$container = $null
try {
    $env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
    $id = podman run -d --rm --network none --memory 512m --cpus 1 `
        --tmpfs /var/lib/postgresql/data -e POSTGRES_PASSWORD -e POSTGRES_DB=catalog_plan_lab `
        docker.io/library/postgres:17-alpine
    if ($LASTEXITCODE -or $id -notmatch '^[a-f0-9]{64}$') { throw 'Could not start plan lab' }
    $container = $id
    for ($i = 0; $i -lt 45; $i++) {
        podman exec $container pg_isready -q -h 127.0.0.1 -U postgres -d catalog_plan_lab
        if (!$LASTEXITCODE) { break }
        Start-Sleep -Seconds 1
    }
    if ($LASTEXITCODE) { throw 'Plan lab readiness timeout' }

    # Pin the baseline explicitly so later migrations cannot silently change the experiment.
    $sql = @(
        'CREATE ROLE catalog_app;'
        Get-Content -Raw (Join-Path $migrations 'V1__create_products.sql')
        Get-Content -Raw (Join-Path $migrations 'V2__product_categories.sql')
        Get-Content -Raw (Join-Path $PSScriptRoot 'catalog-plans.sql')
    )
    ($sql -join "`n") | podman exec -i $container psql -X -v ON_ERROR_STOP=1 -U postgres -d catalog_plan_lab
    if ($LASTEXITCODE) { throw 'Plan comparison failed' }
} finally {
    $env:POSTGRES_PASSWORD = $oldPassword
    if ($container) {
        podman stop $container | Out-Null
        if ($LASTEXITCODE) { throw "Check temporary container $container" }
    }
}
