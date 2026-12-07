# PostgreSQL single-user mode: no TCP listener, credentials, or application database.
param([string]$PgBin='C:/Program Files/PostgreSQL/17/bin')
$ErrorActionPreference='Stop'
$cluster=Join-Path ([IO.Path]::GetTempPath()) ('pusula-maintenance-pg-'+[guid]::NewGuid().ToString('N'))
& (Join-Path $PgBin 'initdb.exe') -D $cluster --no-locale -E UTF8 -A reject -U qa | Out-Null
if($LASTEXITCODE -ne 0){throw 'Local PostgreSQL initialization failed'}
$ddl=(Get-Content -Raw -LiteralPath (Join-Path $PSScriptRoot '../backend/src/main/resources/db/migration/V55__maintenance_tracking.sql')) -replace '[\r\n]+',' '
$sql=@(
'CREATE TABLE companies(id bigint PRIMARY KEY); CREATE TABLE customers(id bigint PRIMARY KEY); CREATE TABLE service_tickets(id bigint PRIMARY KEY);'
'INSERT INTO companies VALUES(1); INSERT INTO customers VALUES(1); INSERT INTO service_tickets VALUES(1);'
$ddl
"INSERT INTO customer_equipment(company_id,customer_id,label,label_key) VALUES(1,1,'Salon','salon'); INSERT INTO service_tickets(id,job_type,equipment_id) VALUES(2,'INSTALLATION',1);"
"SELECT CASE WHEN EXISTS(SELECT 1 FROM service_tickets WHERE id=1 AND job_type IS NULL AND equipment_id IS NULL AND NOT maintenance_applied) AND EXISTS(SELECT 1 FROM customer_equipment WHERE due_date IS NULL) AND to_regclass('ix_equipment_due') IS NOT NULL THEN 'MAINTENANCE_MIGRATION_OK' ELSE 'MAINTENANCE_MIGRATION_FAILED' END;"
)
$result=$sql | & (Join-Path $PgBin 'postgres.exe') --single -D $cluster postgres 2>&1 | Out-String
if($LASTEXITCODE -ne 0 -or $result -match '(ERROR|FATAL|PANIC):' -or $result -notmatch 'MAINTENANCE_MIGRATION_OK'){throw $result}
Write-Output "Historical rows preserved and maintenance schema verified (isolated PostgreSQL). Test cluster: $cluster"
