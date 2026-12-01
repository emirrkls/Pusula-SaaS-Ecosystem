# Starts its own disposable database. Never uses a configured application connection.
param([string]$PgBin='C:/Program Files/PostgreSQL/17/bin')
$ErrorActionPreference='Stop'
$cluster=Join-Path ([IO.Path]::GetTempPath()) ('pusula-retail-qa-'+[guid]::NewGuid().ToString('N'))
$listen=[Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0)
$listen.Start(); $port=$listen.LocalEndpoint.Port; $listen.Stop()
& "$PgBin/initdb.exe" -D $cluster --no-locale -E UTF8 -A reject -U retail_qa | Out-Null
if($LASTEXITCODE -ne 0){throw 'Isolated PostgreSQL initdb failed'}
$secret=[guid]::NewGuid().ToString('N')+[guid]::NewGuid().ToString('N')
$ddl=(Get-Content -Raw -LiteralPath "$PSScriptRoot/../backend/src/main/resources/db/migration/V54__retail_sales.sql") -replace '\s+',' '
# Single-user PostgreSQL reads one command per physical line.
$fixture=@("alter role retail_qa password '$secret';",'create schema retail_v54_fixture;','set search_path=retail_v54_fixture;',
 'create table companies(id bigint primary key);','create table customers(id bigint primary key);','create table service_tickets(id bigint primary key);',
 'insert into companies values(1); insert into customers values(1);', $ddl,
 "insert into retail_sales(company_id,customer_id,request_key,fingerprint,sale_date,payment,total) values(1,1,'11111111-1111-1111-1111-111111111111','test',current_date,'CASH',5);",
 "insert into retail_sale_lines(sale_id,position,kind,product_id,label,quantity,unit_price,months) values(1,0,'PART',42,'Test',1,5,0);",
 "select 'RETAIL_MIGRATION_OK' where (select count(*) from retail_sale_lines)=1 and to_regclass('ix_retail_sales_customer') is not null;")
$proof=$fixture | & "$PgBin/postgres.exe" --single -D $cluster postgres 2>&1 | Out-String
if($LASTEXITCODE -ne 0 -or $proof -match 'ERROR:|FATAL:|PANIC:' -or $proof -notmatch 'RETAIL_MIGRATION_OK'){throw 'V54 failed on isolated PostgreSQL'}
Write-Output 'V54 schema and receipt inserts passed on PostgreSQL.'
Copy-Item -LiteralPath "$PSScriptRoot/retail-test-pg_hba.conf" -Destination (Join-Path $cluster 'retail-qa.conf')
$pgctl=Start-Process -WorkingDirectory $cluster -FilePath "$PgBin/pg_ctl.exe" -WindowStyle Hidden -ArgumentList @('-D',('"{0}"' -f $cluster),'-l',('"{0}/run.log"' -f $cluster),'-o',('"-c listen_addresses=127.0.0.1 -c hba_file=retail-qa.conf -p {0}"' -f $port),'-w','start') -PassThru
if(-not $pgctl.WaitForExit(20000) -or $pgctl.ExitCode -ne 0){throw 'Isolated PostgreSQL did not start'}
$prior=@($env:NETWORK_TEST_JDBC_URL,$env:NETWORK_TEST_DB_USER,$env:NETWORK_TEST_DB_PASSWORD)
Push-Location "$PSScriptRoot/../backend"
try{
 $env:NETWORK_TEST_JDBC_URL="jdbc:postgresql://127.0.0.1:$port/postgres"; $env:NETWORK_TEST_DB_USER='retail_qa'; $env:NETWORK_TEST_DB_PASSWORD=$secret
 mvn --batch-mode --no-transfer-progress "-Dtest=NetworkTicketLifecycleIntegrationTest" test
 if($LASTEXITCODE -ne 0){throw 'PostgreSQL lifecycle regression failed'}
}finally{
 Pop-Location
 $env:NETWORK_TEST_JDBC_URL,$env:NETWORK_TEST_DB_USER,$env:NETWORK_TEST_DB_PASSWORD=$prior
 & "$PgBin/pg_ctl.exe" -D $cluster -m fast -w stop | Out-Null
}
