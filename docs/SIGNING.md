# Release signing

Android only installs an update over an existing app if **both are signed with the same key**.
Your release key is your app's identity. If you lose it, users must uninstall NETLOCK to get updates. If it leaks, someone else can publish "updates" as you.

## Rules

* The keystore and its password **never** go into git. `.gitignore` excludes `*.jks`, `*.keystore`, `*.p12`, `keystore.properties`, `signing/` and `.env`.
* Passwords are never hard-coded in `build.gradle.kts`. The build reads them from the git-ignored `keystore.properties` file or from environment variables.

## 1. Create the key (one time)

```powershell
.\scripts\create-release-keystore.ps1
```

* Creates a 4096-bit RSA key in a PKCS12 keystore at `%USERPROFILE%\.netlock-signing\netlock-release.jks`, outside the project, readable only by your Windows account. The key is valid for about 27 years.
* Asks for a password using hidden input. The password is passed to `keytool` through an environment variable and never appears on a command line.
* Writes `keystore.properties` (git-ignored) in the project root with `storeFile` and `keyAlias`. It also stores the password **only if you choose to**. Otherwise, the build asks for it.

## 2. Back it up. Do this now.

Store **both** the `.jks` file and the password in **two separate safe places**, for example:
1. a password manager entry with the `.jks` attached, and
2. an encrypted USB drive or offline backup.

Don't email the key to yourself. Don't put it in cloud folders that sync unencrypted. Don't commit it, even to a private repository.

Write down the certificate fingerprint so you can confirm later that releases come from your key:

```powershell
keytool -list -v -keystore "$env:USERPROFILE\.netlock-signing\netlock-release.jks" -alias netlock
```

## 3. Build a signed release

```powershell
.\scripts\build-release.ps1
```

This runs the unit tests and lint, builds the R8-optimised release, checks the signature with `apksigner verify --print-certs`, and writes `dist\NETLOCK-v<version>.apk` with a `.sha256` file. If the APK isn't signed, the script stops.

### Using environment variables instead of keystore.properties (for example in CI)

| Variable | Meaning |
|---|---|
| `NETLOCK_KEYSTORE` | Absolute path to the `.jks` |
| `NETLOCK_KEYSTORE_PASSWORD` | Keystore password |
| `NETLOCK_KEY_ALIAS` | Key alias (`netlock`) |
| `NETLOCK_KEY_PASSWORD` | Key password (same as the keystore password for PKCS12) |

For GitHub Actions, store the keystore as a base64 **repository secret**, decode it into `$RUNNER_TEMP` during the job, and pass the variables above from secrets. Never print them in logs.

## 4. Future updates

1. Increase `versionCode` (must go up every release) and `versionName` in `app/build.gradle.kts`.
2. Run `.\scripts\build-release.ps1` with the **same** keystore.
3. Check that the certificate SHA-256 printed by `apksigner` matches the fingerprint you wrote down.

The release config signs with APK Signature Scheme v2 and v3. v1 is skipped automatically because minSdk is 26. If you ever need to rotate the key, use `apksigner rotate` (APK Signature Scheme v3.1 key rotation) so existing installs keep updating. Don't just create a new keystore.
