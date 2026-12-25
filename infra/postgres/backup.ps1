# Backs up the service databases to backups\<timestamp>\<database>.dump
#   powershell -ExecutionPolicy Bypass -File infra\postgres\backup.ps1
# Asks for the postgres password unless PGPASSWORD is set.
param(
    [string[]]$Database = @('users', 'payments', 'ledger', 'notifications'),
    [string]$OutputRoot = (Join-Path $PSScriptRoot '..\..\backups'),
    [int]$Port = 5433,
    [string]$PgBin = 'C:\Program Files\PostgreSQL\17\bin'
)
$ErrorActionPreference = 'Stop'

$askedForPassword = -not $env:PGPASSWORD
if ($askedForPassword) {
    $secure = Read-Host 'Password for postgres' -AsSecureString
    $env:PGPASSWORD = (New-Object Net.NetworkCredential('', $secure)).Password
}
try {
    $folder = Join-Path $OutputRoot (Get-Date -Format 'yyyy-MM-dd_HHmmss')
    New-Item -ItemType Directory -Path $folder | Out-Null
    $folder = (Resolve-Path $folder).Path

    foreach ($db in $Database) {
        $file = Join-Path $folder "$db.dump"
        & "$PgBin\pg_dump.exe" -w -h localhost -p $Port -U postgres -Fc -f $file $db
        if ($LASTEXITCODE -ne 0) { throw "Backup of '$db' failed. The backup in $folder is incomplete." }
        Write-Host "Backed up $db"
    }
    Write-Host "Backup complete: $folder"
}
finally {
    if ($askedForPassword) { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue }
}
