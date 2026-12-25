# Replaces the contents of one database with a backup made by backup.ps1. Stop its service first.
#   powershell -ExecutionPolicy Bypass -File infra\postgres\restore.ps1 -Database payments -BackupFile backups\<timestamp>\payments.dump
# The database must exist (init.sql). Runs in one transaction: if it fails, current data is kept.
[CmdletBinding(SupportsShouldProcess, ConfirmImpact = 'High')]
param(
    [Parameter(Mandatory)][ValidateSet('users', 'payments', 'ledger', 'notifications')][string]$Database,
    [Parameter(Mandatory)][string]$BackupFile,
    [int]$Port = 5433,
    [string]$PgBin = 'C:\Program Files\PostgreSQL\17\bin'
)
$ErrorActionPreference = 'Stop'

$BackupFile = (Resolve-Path $BackupFile).Path
if ([IO.Path]::GetFileNameWithoutExtension($BackupFile) -ne $Database) {
    throw "$BackupFile is not a backup of '$Database'."
}
if (-not $PSCmdlet.ShouldProcess("database '$Database' on port $Port", "Replace ALL data with $BackupFile")) { return }

$askedForPassword = -not $env:PGPASSWORD
if ($askedForPassword) {
    $secure = Read-Host 'Password for postgres' -AsSecureString
    $env:PGPASSWORD = (New-Object Net.NetworkCredential('', $secure)).Password
}
$sql = [IO.Path]::GetTempFileName()
try {
    & "$PgBin\pg_restore.exe" -f $sql $BackupFile
    if ($LASTEXITCODE -ne 0) { throw "Could not read $BackupFile. Nothing was changed." }

    $reset = "SET lock_timeout = '10s'; DROP SCHEMA public CASCADE; " +
        'CREATE SCHEMA public AUTHORIZATION pg_database_owner; GRANT USAGE ON SCHEMA public TO PUBLIC;'
    & "$PgBin\psql.exe" -w -X -q -h localhost -p $Port -U postgres -d $Database `
        -v ON_ERROR_STOP=1 --single-transaction -o NUL -c $reset -f $sql
    if ($LASTEXITCODE -ne 0) { throw "Restore of '$Database' failed. Its existing data was kept." }
    Write-Host "Restored $Database from $BackupFile"
}
finally {
    Remove-Item $sql -ErrorAction SilentlyContinue
    if ($askedForPassword) { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue }
}
