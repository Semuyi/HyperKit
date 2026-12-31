[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][string]$OutputPath,
    [Parameter(Mandatory)][string]$StoreFile,
    [Parameter(Mandatory)][string]$BuildTools,
    [Parameter(Mandatory)][ValidateSet('debug', 'release')][string]$Variant
)
$ErrorActionPreference = 'Stop'
$signer = Join-Path $BuildTools 'apksigner.bat'
$proof = [IO.Path]::ChangeExtension($StoreFile, 'lineage')
$protected = [IO.Path]::ChangeExtension($StoreFile, 'dpapi')
$certificate = 'f56734157fa5591d7a092deffcb950f0fdf332bc073078165f515741a85a9871'
$previous = '4e67d46e45aefe89a23085db80da031ddf125bc439c0342c500e893bf3781719'

$manifest = & (Join-Path $BuildTools 'aapt2.exe') dump badging $Apk
if ($LASTEXITCODE -ne 0 -or !($manifest -match "^package: name='io.github.semuyi.hyperkit' ") -or
    [bool]($manifest -match '^application-debuggable') -ne ($Variant -eq 'debug')) {
    throw "Expected a HyperKit $Variant APK."
}

$pending = "$OutputPath.$([Guid]::NewGuid().ToString('N')).pending"
try {
    try {
        $password = Get-Content -Raw -LiteralPath $protected | ConvertTo-SecureString
        $env:HK_RELEASE_PASSWORD = [Net.NetworkCredential]::new('', $password).Password
        & $signer sign --ks $StoreFile --ks-key-alias hyperkit `
            --ks-pass env:HK_RELEASE_PASSWORD --key-pass env:HK_RELEASE_PASSWORD `
            --lineage $proof --rotation-min-sdk-version 33 `
            --v1-signing-enabled false --v2-signing-enabled false `
            --v3-signing-enabled true --v4-signing-enabled false --out $pending $Apk
        if ($LASTEXITCODE -ne 0) { throw 'Signing failed.' }
    } finally {
        [Environment]::SetEnvironmentVariable('HK_RELEASE_PASSWORD', $null, 'Process')
        if ($password) { $password.Dispose() }
    }
    $verified = & $signer verify --print-certs $pending
    if ($LASTEXITCODE -ne 0 -or !($verified -match "certificate SHA-256 digest: $certificate$")) {
        throw 'Expected the HyperKit 1.0 certificate.'
    }
    $history = & $signer lineage --in $pending --print-certs
    if ($LASTEXITCODE -ne 0 -or
        !($history -match "Signer #1 in lineage certificate SHA-256 digest: $previous$") -or
        !($history -match "Signer #2 in lineage certificate SHA-256 digest: $certificate$") -or
        ($history -match 'Has (installed data|permission) capability\s*:\s*true').Count -ne 4 -or
        ($history -match 'Has rollback capability\s*:\s*true')) {
        throw 'The HyperKit certificate history or upgrade permissions do not match.'
    }
    Move-Item -LiteralPath $pending -Destination $OutputPath -Force
} finally {
    if (Test-Path -LiteralPath $pending) { Remove-Item -LiteralPath $pending }
}
