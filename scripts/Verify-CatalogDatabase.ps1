$ErrorActionPreference = 'Stop'
$name = 'shopsphere-catalog-pg17'
$volume = "$name-data"
$key = Join-Path $env:LOCALAPPDATA "$name.xml"

function New-CatalogPassword {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    [Convert]::ToBase64String($bytes)
}

podman container exists $name
if ($LASTEXITCODE -eq 1) {
    podman volume exists $volume
    if ($LASTEXITCODE -ne 1 -or (Test-Path $key)) { throw 'Existing Catalog data or credential. Check before provisioning.' }
    New-CatalogPassword | podman secret create "$name-admin" -
    if ($LASTEXITCODE) { throw 'Admin secret creation failed' }
    podman run -d --name $name --secret "$name-admin" --memory 384m --cpus 1 `
        -e "POSTGRES_PASSWORD_FILE=/run/secrets/$name-admin" -e POSTGRES_DB=catalog `
        -p 127.0.0.1:55432:5432 -v "${volume}:/var/lib/postgresql/data" docker.io/library/postgres:17-alpine
    if ($LASTEXITCODE) { throw 'Container creation failed' }
    $password = ConvertTo-SecureString (New-CatalogPassword) -AsPlainText -Force
    [PSCredential]::new('catalog_app', $password) | Export-Clixml -Path $key -NoClobber
} elseif ($LASTEXITCODE -eq 0) {
    podman start $name
    if ($LASTEXITCODE) { throw 'Container start failed' }
} else { throw 'Check podman machine start' }

$credential = Import-Clixml $key
for ($attempt = 0; $attempt -lt 30; $attempt++) {
    podman exec $name pg_isready -q -h 127.0.0.1 -U postgres -d catalog
    if (!$LASTEXITCODE) { break }
    Start-Sleep -Seconds 1
}
if ($LASTEXITCODE) { throw 'PostgreSQL readiness timeout' }

$role = podman exec $name psql -U postgres -d catalog -Atc "SELECT rolname FROM pg_roles WHERE rolname='catalog_app'"
if ($LASTEXITCODE) { throw 'Role lookup failed' }
if (!$role) {
    $value = $credential.GetNetworkCredential().Password
    if ($value -notmatch '^[A-Za-z0-9+/]{43}=$') { throw 'Invalid local credential' }
    @"
BEGIN;
REVOKE CONNECT ON DATABASE postgres FROM PUBLIC;
REVOKE CONNECT ON DATABASE template1 FROM PUBLIC;
REVOKE ALL ON DATABASE catalog FROM PUBLIC;
CREATE ROLE catalog_app LOGIN PASSWORD '$value';
GRANT CONNECT ON DATABASE catalog TO catalog_app;
COMMIT;
"@ | podman exec -i $name psql -v ON_ERROR_STOP=1 -U postgres -d catalog
    if ($LASTEXITCODE) { throw 'Catalog role setup failed' }
}
$migrationKey = Join-Path $env:LOCALAPPDATA "$name-migrator.xml"
$owner = podman exec $name psql -U postgres -d catalog -Atc "SELECT rolname FROM pg_roles WHERE rolname='catalog_migrator'"
if ($LASTEXITCODE) { throw 'Migration role lookup failed' }
if (!$owner) {
    if (!(Test-Path $migrationKey)) {
        $secret = ConvertTo-SecureString (New-CatalogPassword) -AsPlainText -Force
        [PSCredential]::new('catalog_migrator', $secret) | Export-Clixml -Path $migrationKey -NoClobber
    }
    $value = (Import-Clixml $migrationKey).GetNetworkCredential().Password
    if ($value -notmatch '^[A-Za-z0-9+/]{43}=$') { throw 'Invalid migration credential' }
    @"
BEGIN;
CREATE ROLE catalog_migrator LOGIN PASSWORD '$value';
GRANT CONNECT ON DATABASE catalog TO catalog_migrator;
GRANT USAGE, CREATE ON SCHEMA public TO catalog_migrator;
COMMIT;
"@ | podman exec -i $name psql -v ON_ERROR_STOP=1 -U postgres -d catalog
    if ($LASTEXITCODE) { throw 'Migration role setup failed' }
}
$previousMigration = $env:CATALOG_MIGRATION_PASSWORD
$previous = $env:CATALOG_DB_PASSWORD
try {
    $env:CATALOG_DB_PASSWORD = $credential.GetNetworkCredential().Password
    $env:CATALOG_MIGRATION_PASSWORD = (Import-Clixml $migrationKey).GetNetworkCredential().Password
    mvn -B -ntp -f "$PSScriptRoot/../services/product-service/pom.xml" verify
    if ($LASTEXITCODE) { throw 'Catalog verification failed' }
} finally {
    $env:CATALOG_MIGRATION_PASSWORD = $previousMigration
    $env:CATALOG_DB_PASSWORD = $previous
}

