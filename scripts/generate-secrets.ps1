param(
    [switch]$RotateSnmp,
    [switch]$RotateWeb
)

$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$secretDirectory = Join-Path $projectRoot 'runtime-secrets'
New-Item -ItemType Directory -Path $secretDirectory -Force | Out-Null

function New-RandomSecret {
    $bytes = New-Object byte[] 32
    $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $generator.GetBytes($bytes)
    } finally {
        $generator.Dispose()
    }
    return [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

$secretNames = @(
    'oracle_password',
    'oracle_app_password',
    'trap_api_token',
    'web_viewer_password',
    'snmpv3_auth_passphrase',
    'snmpv3_priv_passphrase'
)

foreach ($secretName in $secretNames) {
    $path = Join-Path $secretDirectory $secretName
    $rotateThisSecret = ($RotateSnmp -and $secretName.StartsWith('snmpv3_')) `
        -or ($RotateWeb -and $secretName -eq 'web_viewer_password')
    if ($rotateThisSecret -or -not (Test-Path -LiteralPath $path)) {
        [IO.File]::WriteAllText($path, (New-RandomSecret), [Text.UTF8Encoding]::new($false))
        $action = if ($rotateThisSecret) { 'Rotated' } else { 'Generated' }
        Write-Host "$action secret: runtime-secrets/$secretName"
    } else {
        Write-Host "Keeping existing secret: runtime-secrets/$secretName"
    }
}
