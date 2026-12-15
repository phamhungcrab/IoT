param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("BootstrapDemo", "IssueIntermediate", "IssueDevice", "SignNonce")]
    [string]$Action,

    [string]$SecretsRoot = "",
    [string]$StationName = "factory-g1",
    [string]$SerialNumber = "",
    [string]$ModelCode = "ENV_NODE_V1",
    [string]$Nonce = ""
)

$ErrorActionPreference = "Stop"

$BackendDir = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
if ([string]::IsNullOrWhiteSpace($SecretsRoot)) {
    $SecretsRoot = Join-Path $BackendDir ".pki-secrets"
} elseif (-not [System.IO.Path]::IsPathRooted($SecretsRoot)) {
    $SecretsRoot = [System.IO.Path]::GetFullPath((Join-Path (Get-Location).Path $SecretsRoot))
}

$RootDir = Join-Path $SecretsRoot "root"
$InterDir = Join-Path (Join-Path $SecretsRoot "intermediate") $StationName
$DevicesRoot = Join-Path $SecretsRoot "devices"

function Invoke-PkiCli {
    param([string[]]$CliArgs)
    Push-Location $BackendDir
    try {
        $argLine = ($CliArgs | ForEach-Object {
            if ($_ -match '\s') { '"' + $_ + '"' } else { $_ }
        }) -join ' '

        $gradleWrapper = if ($IsLinux -or $IsMacOS) { "./gradlew" } else { ".\gradlew.bat" }
        & $gradleWrapper :pki-cli:run --quiet "--args=$argLine"
        if ($LASTEXITCODE -ne 0) {
            throw "PKI CLI failed with exit code $LASTEXITCODE"
        }
    }
    finally {
        Pop-Location
    }
}

switch ($Action) {
    "BootstrapDemo" {
        if (-not (Test-Path (Join-Path $RootDir "root-ca.key.pem"))) {
            Invoke-PkiCli @("init-root-ca", "--out-dir", $RootDir)
        } else {
            Write-Host "Root CA already exists at $RootDir (skipping init-root-ca)"
        }

        if (-not (Test-Path (Join-Path $InterDir "intermediate.key.pem"))) {
            Invoke-PkiCli @("issue-intermediate-ca", "--root-dir", $RootDir, "--out-dir", $InterDir, "--name", $StationName)
        } else {
            Write-Host "Intermediate CA already exists at $InterDir (skipping issue-intermediate-ca)"
        }

        Invoke-PkiCli @("issue-device-cert", "--intermediate-dir", $InterDir, "--out-dir", (Join-Path $DevicesRoot "node-a"), "--serial", "node-a", "--model", "ENV_NODE_V1")
        Invoke-PkiCli @("issue-device-cert", "--intermediate-dir", $InterDir, "--out-dir", (Join-Path $DevicesRoot "node-b"), "--serial", "node-b", "--model", "SEC_NODE_V1")
        Write-Host ""
        Write-Host "BootstrapDemo completed. Trust Anchor PEM:"
        Write-Host ("  " + (Join-Path $RootDir "root-ca.cert.pem"))
    }
    "IssueIntermediate" {
        Invoke-PkiCli @("issue-intermediate-ca", "--root-dir", $RootDir, "--out-dir", $InterDir, "--name", $StationName)
    }
    "IssueDevice" {
        if ([string]::IsNullOrWhiteSpace($SerialNumber)) {
            throw "-SerialNumber is required for IssueDevice"
        }
        $OutDir = Join-Path $DevicesRoot $SerialNumber
        Invoke-PkiCli @("issue-device-cert", "--intermediate-dir", $InterDir, "--out-dir", $OutDir, "--serial", $SerialNumber, "--model", $ModelCode)
    }
    "SignNonce" {
        if ([string]::IsNullOrWhiteSpace($SerialNumber) -or [string]::IsNullOrWhiteSpace($Nonce)) {
            throw "-SerialNumber and -Nonce are required for SignNonce"
        }
        $KeyPath = Join-Path (Join-Path $DevicesRoot $SerialNumber) "device.key.pem"
        Invoke-PkiCli @("sign-nonce", "--key", $KeyPath, "--nonce", $Nonce)
    }
}