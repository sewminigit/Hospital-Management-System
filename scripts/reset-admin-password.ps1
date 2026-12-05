param(
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^[^@\s]+@[^@\s]+\.[^@\s]+$')]
    [string] $Email
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $root '.env'
if (-not (Test-Path $envFile)) { throw 'Missing local .env file.' }

$values = @{}
Get-Content $envFile | ForEach-Object {
    if ($_ -match '^([^=]+)=(.*)$') { $values[$matches[1]] = $matches[2] }
}

$securePassword = Read-Host 'New administrator password' -AsSecureString
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
try {
    $plainPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    if ($plainPassword.Length -lt 14) { throw 'Use a password with at least 14 characters.' }
    $sql = @'
CREATE EXTENSION IF NOT EXISTS pgcrypto;
UPDATE users
SET password_hash = crypt(:'reset_password', gen_salt('bf', 12)), auth_version = auth_version + 1
WHERE LOWER(email) = LOWER(:'reset_email');
UPDATE refresh_token_families
SET revoked_at = CURRENT_TIMESTAMP, revocation_reason = 'administrator password reset'
WHERE user_id IN (SELECT id FROM users WHERE LOWER(email) = LOWER(:'reset_email')) AND revoked_at IS NULL;
UPDATE refresh_tokens SET revoked_at = CURRENT_TIMESTAMP
WHERE family_id IN (SELECT id FROM refresh_token_families WHERE user_id IN (SELECT id FROM users WHERE LOWER(email) = LOWER(:'reset_email'))) AND revoked_at IS NULL;
'@
    $sql | docker compose -f (Join-Path $root 'docker-compose.yml') exec -T -e "PGPASSWORD=$($values['POSTGRES_PASSWORD'])" db psql -h 127.0.0.1 -U $values['POSTGRES_USER'] -d $values['POSTGRES_DB'] -v "reset_email=$Email" -v "reset_password=$plainPassword" -v ON_ERROR_STOP=1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'Administrator password reset failed.' }
    Write-Output 'Administrator password reset completed; all sessions for that account were revoked.'
}
finally {
    if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
    Remove-Variable plainPassword -ErrorAction SilentlyContinue
}
