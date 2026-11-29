# An isolated PostgreSQL cluster in TEMP; single-user mode never opens a network listener.
param([string]$PgBin = 'C:\Program Files\PostgreSQL\17\bin')
$ErrorActionPreference = 'Stop'
$cluster = Join-Path ([IO.Path]::GetTempPath()) ('pusula-warranty-pg-'+[guid]::NewGuid().ToString('N'))
& (Join-Path $PgBin 'initdb.exe') -D $cluster --no-locale -E UTF8 -A reject -U qa
if ($LASTEXITCODE -ne 0) { throw 'Could not initialize the isolated cluster' }
$ddl = Get-Content -Raw -LiteralPath (Join-Path $PSScriptRoot '../backend/src/main/resources/db/migration/V53__ticket_proposal_lines_and_warranties.sql')
$sql = @(
    'CREATE TABLE proposal_items(id bigint);'
    'CREATE TABLE service_tickets(id bigint, company_id bigint);'
    'INSERT INTO service_tickets VALUES(1,7);'
    $ddl
    "SELECT CASE WHEN EXISTS(SELECT 1 FROM service_tickets WHERE id=1 AND quote_plan IS NULL AND itemized_warranty_terms IS NULL) AND to_regclass('ux_ticket_warranty_request') IS NOT NULL THEN 'WARRANTY_MIGRATION_OK' ELSE 'WARRANTY_MIGRATION_FAILED' END;"
)
$result = $sql | & (Join-Path $PgBin 'postgres.exe') --single -D $cluster postgres 2>&1 | Out-String
if ($LASTEXITCODE -ne 0 -or $result -match 'ERROR:|FATAL:|PANIC:' -or $result -notmatch 'WARRANTY_MIGRATION_OK') { throw $result }
Write-Output "PostgreSQL migration and historical-row preservation passed. Scratch data: $cluster"
