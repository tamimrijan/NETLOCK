<#
.SYNOPSIS
  Builds, tests, signs and verifies the NETLOCK release APK, then places it in dist\.

.DESCRIPTION
  Runs unit tests and lint, builds the R8-optimised release APK, verifies the APK signature
  with apksigner and writes a SHA-256 checksum file. Refuses to produce an unsigned "release".

  Signing comes from keystore.properties (see create-release-keystore.ps1) and/or the
  NETLOCK_KEYSTORE / NETLOCK_KEYSTORE_PASSWORD / NETLOCK_KEY_ALIAS / NETLOCK_KEY_PASSWORD
  environment variables. If the password is not saved, you are prompted for it securely.
#>
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$props = @{}
if (Test-Path "keystore.properties") {
    Get-Content "keystore.properties" | ForEach-Object {
        if ($_ -match '^\s*([^#=]+)=(.*)$') { $props[$matches[1].Trim()] = $matches[2] }
    }
}
if (-not $props.ContainsKey("storeFile") -and -not $env:NETLOCK_KEYSTORE) {
    throw "No signing key configured. Run .\scripts\create-release-keystore.ps1 first (see docs/SIGNING.md)."
}
$clearPw = $false
if (-not $props.ContainsKey("storePassword") -and -not $env:NETLOCK_KEYSTORE_PASSWORD) {
    $secure = Read-Host "Keystore password" -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    $env:NETLOCK_KEYSTORE_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    if (-not $env:NETLOCK_KEY_PASSWORD) { $env:NETLOCK_KEY_PASSWORD = $env:NETLOCK_KEYSTORE_PASSWORD }
    $clearPw = $true
}

try {
    & .\gradlew.bat clean :app:testDebugUnitTest :app:lintRelease :app:assembleRelease --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed." }
} finally {
    if ($clearPw) {
        Remove-Item Env:\NETLOCK_KEYSTORE_PASSWORD -ErrorAction SilentlyContinue
        Remove-Item Env:\NETLOCK_KEY_PASSWORD -ErrorAction SilentlyContinue
    }
}

$apk = "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apk)) {
    throw "Signed APK not found (only an unsigned one was produced?). Check your signing configuration."
}

$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA "Android\Sdk" }
$apksigner = Get-ChildItem (Join-Path $sdk "build-tools") -Directory | Sort-Object Name -Descending |
    ForEach-Object { Join-Path $_.FullName "apksigner.bat" } | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $apksigner) { throw "apksigner not found in $sdk\build-tools." }

& $apksigner verify --verbose --print-certs $apk
if ($LASTEXITCODE -ne 0) { throw "APK signature verification FAILED." }

$version = (Select-String -Path "app\build.gradle.kts" -Pattern 'versionName = "([^"]+)"').Matches[0].Groups[1].Value
New-Item -ItemType Directory -Force -Path dist | Out-Null
$out = "dist\NETLOCK-v$version.apk"
Copy-Item $apk $out -Force
$hash = (Get-FileHash $out -Algorithm SHA256).Hash.ToLower()
"$hash  NETLOCK-v$version.apk" | Set-Content "$out.sha256" -Encoding ascii

Write-Host ""
Write-Host "Signed and verified: $out" -ForegroundColor Green
Write-Host "SHA-256: $hash"
