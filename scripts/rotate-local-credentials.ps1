[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$envPath = Join-Path $root '.env'
$composePath = Join-Path $root 'docker-compose.yml'
$keystorePath = Join-Path $root 'secrets\hms-jwt.p12'
$temporaryKeystorePath = Join-Path $root 'secrets\hms-jwt.rotation.p12'

if (!(Test-Path -LiteralPath $envPath) -or !(Test-Path -LiteralPath $keystorePath)) { throw 'Required local credential files are missing.' }

$values = @{}
foreach ($line in Get-Content -LiteralPath $envPath) {
    if ($line -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') { $values[$matches[1]] = $matches[2] }
}
foreach ($name in 'POSTGRES_DB','POSTGRES_USER','POSTGRES_PASSWORD','DATABASE_PASSWORD','JWT_KEYSTORE_PASSWORD','JWT_KEY_PASSWORD') {
    if ([string]::IsNullOrWhiteSpace($values[$name])) { throw "Missing required local configuration: $name" }
}

function New-LocalSecret {
    $bytes = [byte[]]::new(32)
    $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes) } finally { $generator.Dispose() }
    return [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+','-').Replace('/','_')
}

$newDatabasePassword = New-LocalSecret
$newKeystorePassword = New-LocalSecret
$javaSettings = cmd.exe /c 'java -XshowSettings:properties -version 2>&1'
$javaHome = (($javaSettings | Select-String 'java.home').ToString() -replace '^.*=\s*','').Trim()
$keytool = Join-Path $javaHome 'bin\keytool.exe'
if (!(Test-Path -LiteralPath $keytool)) { throw 'Java keytool is unavailable.' }

try {
    Write-Host 'Stopping backend before credential rotation...'
    & docker compose -f $composePath stop backend | Out-Null

    Remove-Item -LiteralPath $temporaryKeystorePath -Force -ErrorAction SilentlyContinue
    $previousErrorActionPreference = $ErrorActionPreference
    try { $ErrorActionPreference = 'Continue'; & $keytool -genkeypair -alias $values['JWT_KEY_ALIAS'] -keyalg RSA -keysize 2048 -storetype PKCS12 -keystore $temporaryKeystorePath -storepass $newKeystorePassword -keypass $newKeystorePassword -dname 'CN=HMS Local JWT' -validity 3650 -noprompt 2>$null | Out-Null } finally { $ErrorActionPreference = $previousErrorActionPreference }
    if ($LASTEXITCODE -ne 0) { throw 'JWT keystore generation failed.' }

    $role = $values['POSTGRES_USER'].Replace('"','""')
    $sql = "ALTER ROLE `"$role`" PASSWORD '$newDatabasePassword';"
    $sql | & docker compose -f $composePath exec -T db sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" psql -h 127.0.0.1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1' | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL password rotation failed.' }

    $replacement = @{ POSTGRES_PASSWORD = $newDatabasePassword; DATABASE_PASSWORD = $newDatabasePassword; JWT_KEYSTORE_PASSWORD = $newKeystorePassword; JWT_KEY_PASSWORD = $newKeystorePassword }
    $updated = Get-Content -LiteralPath $envPath | ForEach-Object {
        $line = $_
        foreach ($entry in $replacement.GetEnumerator()) {
            if ($line -match "^$([regex]::Escape($entry.Key))=") { $line = "$($entry.Key)=$($entry.Value)"; break }
        }
        $line
    }
    Set-Content -LiteralPath $envPath -Value $updated
    [System.IO.File]::Copy($temporaryKeystorePath, $keystorePath, $true)
    Remove-Item -LiteralPath $temporaryKeystorePath -Force

    Write-Host 'Recreating database and backend containers without removing volumes...'
    & docker compose -f $composePath up -d --force-recreate db backend | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Container recreation failed.' }
    Write-Host 'Local credentials rotated. New values were not displayed.'
} finally {
    Remove-Item -LiteralPath $temporaryKeystorePath -Force -ErrorAction SilentlyContinue
}
