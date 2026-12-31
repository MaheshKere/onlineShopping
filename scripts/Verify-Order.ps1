$ErrorActionPreference = 'Stop'
$previous = @{}
foreach ($key in 'POSTGRES_PASSWORD','ORDER_DB_PASSWORD','ORDER_MIGRATION_PASSWORD','ORDER_DB_URL') {
    $previous[$key] = [Environment]::GetEnvironmentVariable($key)
}
$container = $null
try {
    $env:POSTGRES_PASSWORD = [guid]::NewGuid().ToString('N')
    $env:ORDER_MIGRATION_PASSWORD = $env:POSTGRES_PASSWORD
    $env:ORDER_DB_PASSWORD = [guid]::NewGuid().ToString('N')
    $id = podman run -d --rm --memory 384m --cpus 1 -p 127.0.0.1::5432 `
        --tmpfs /var/lib/postgresql/data -e POSTGRES_PASSWORD -e POSTGRES_USER=order_migrator `
        -e POSTGRES_DB=order_lifecycle_test docker.io/library/postgres:17-alpine
    if ($LASTEXITCODE -or $id -notmatch '^[a-f0-9]{64}$') { throw 'Failed to launch isolated database' }
    $container = $id
    $address = podman port $container 5432/tcp
    if ($address -notmatch '^127[.]0[.]0[.]1:[0-9]+$') { throw 'Unexpected database binding' }
    $env:ORDER_DB_URL = "jdbc:postgresql://$address/order_lifecycle_test"
    for ($i = 0; $i -lt 30; $i++) {
        podman exec $container pg_isready -q -h 127.0.0.1 -U order_migrator -d order_lifecycle_test
        if (!$LASTEXITCODE) { break }
        Start-Sleep -Seconds 1
    }
    if ($LASTEXITCODE) { throw 'Database readiness timeout' }
    "CREATE ROLE order_app LOGIN PASSWORD '$env:ORDER_DB_PASSWORD';" |
        podman exec -i $container psql -v ON_ERROR_STOP=1 -U order_migrator -d order_lifecycle_test
    if ($LASTEXITCODE) { throw 'Could not initialize test role' }
    mvn -B -ntp -f "$PSScriptRoot/../services/order-service/pom.xml" '-Dtest=OrderIT' verify
    if ($LASTEXITCODE) { throw 'Order creation failed' }
    mvn -B -ntp -f "$PSScriptRoot/../services/order-service/pom.xml" '-Dtest=RestartIT' test
    if ($LASTEXITCODE) { throw 'order test failed' }
} finally {
    foreach ($key in $previous.Keys) {
        [Environment]::SetEnvironmentVariable($key, $previous[$key])
    }
    if ($container) { podman stop $container | Out-Null }
}
