<#
.SYNOPSIS
  Creates the NETLOCK release signing key OUTSIDE the repository and links it to the build.

.DESCRIPTION
  - The keystore is written to %USERPROFILE%\.netlock-signing\ (never inside the project).
  - Passwords are read as secure input and passed to keytool through environment variables,
    so they never appear on a command line, in shell history or in process listings.
  - Writes a git-ignored keystore.properties in the project root that points to the keystore.
    By default the password is NOT saved there; you then provide it at build time through the
    NETLOCK_KEYSTORE_PASSWORD environment variable (see docs/SIGNING.md).

  BACK UP THE KEYSTORE AND PASSWORD. If you lose either, you can never publish an update that
  installs over existing copies of NETLOCK – users would have to uninstall first.
#>
param(
    [string]$KeystoreDir = (Join-Path $env:USERPROFILE ".netlock-signing"),
    [string]$Alias = "netlock",
    [string]$DistinguishedName = "CN=NETLOCK, O=NETLOCK, C=US"
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$keystore = Join-Path $KeystoreDir "netlock-release.jks"

$keytool = "keytool"
if ($env:JAVA_HOME) { $keytool = Join-Path $env:JAVA_HOME "bin\keytool.exe" }
if (-not (Get-Command $keytool -ErrorAction SilentlyContinue)) { throw "keytool not found. Install a JDK 17+ and/or set JAVA_HOME." }

if (Test-Path $keystore) {
    throw "A keystore already exists at $keystore. Refusing to overwrite your signing identity."
}
New-Item -ItemType Directory -Force -Path $KeystoreDir | Out-Null

function Read-Secret([string]$prompt) {
    $secure = Read-Host -Prompt $prompt -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
}

$pw1 = Read-Secret "Choose a keystore password (min. 12 characters)"
if ($pw1.Length -lt 12) { throw "Password too short." }
$pw2 = Read-Secret "Repeat the password"
if ($pw1 -ne $pw2) { throw "Passwords do not match." }

$env:NETLOCK_KS_PW = $pw1
try {
    # PKCS12 keystores use a single password for the store and the key.
    & $keytool -genkeypair -v `
        -storetype PKCS12 -keystore $keystore `
        -alias $Alias -keyalg RSA -keysize 4096 -validity 10000 `
        -dname $DistinguishedName `
        -storepass:env NETLOCK_KS_PW -keypass:env NETLOCK_KS_PW
    if ($LASTEXITCODE -ne 0) { throw "keytool failed." }
} finally {
    Remove-Item Env:\NETLOCK_KS_PW -ErrorAction SilentlyContinue
}

$save = Read-Host "Save the password in the git-ignored keystore.properties for convenience? (y/N)"
$storePath = $keystore.Replace('\', '/')
$lines = @("storeFile=$storePath", "keyAlias=$Alias")
if ($save -match '^[yY]') {
    $lines += "storePassword=$pw1"
    $lines += "keyPassword=$pw1"
}
$propsFile = Join-Path $projectRoot "keystore.properties"
Set-Content -Path $propsFile -Value $lines -Encoding ascii
$pw1 = $null; $pw2 = $null

# Restrict the keystore folder to the current user.
icacls $KeystoreDir /inheritance:r /grant:r "$($env:USERNAME):(OI)(CI)F" | Out-Null

Write-Host ""
Write-Host "Keystore created: $keystore" -ForegroundColor Green
Write-Host "Linked via:       $propsFile (git-ignored)"
Write-Host ""
Write-Host "NEXT: back up $keystore and your password to two safe places (e.g. a password manager + offline drive)." -ForegroundColor Yellow
Write-Host "Then build the signed release with:  .\scripts\build-release.ps1"
