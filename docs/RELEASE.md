# Publishing a GitHub release

Only publish after the [device checklist](TESTING.md#device-test-checklist-to-be-completed-by-the-tester) passes on at least one physical phone, and you've recorded the results in `docs/TESTING.md`.

## 1. Build the signed APK

```powershell
.\scripts\build-release.ps1
```

This produces `dist\NETLOCK-v1.0.0.apk` and `dist\NETLOCK-v1.0.0.apk.sha256`. The `dist\` folder is git-ignored. The APK is attached to the release; it is not committed.

## 2. Push the source

```powershell
git init
git add .
git status          # confirm that NO keystore.properties, *.jks, local.properties or dist/ appear
git commit -m "NETLOCK 1.0.0"
git branch -M main
git remote add origin https://github.com/<you>/netlock.git
git push -u origin main
```

## 3. Create the release

Using the GitHub CLI:

```powershell
git tag -a v1.0.0 -m "NETLOCK 1.0.0"
git push origin v1.0.0
gh release create v1.0.0 dist\NETLOCK-v1.0.0.apk dist\NETLOCK-v1.0.0.apk.sha256 --title "NETLOCK 1.0.0: Per-app internet firewall" --notes-file docs\release-notes\v1.0.0.md
```

Or on the website: **Releases → Draft a new release**. Choose tag `v1.0.0`, set the title to `NETLOCK 1.0.0: Per-app internet firewall`, paste the contents of `docs/release-notes/v1.0.0.md`, attach both files from `dist\`, then publish.

The APK can then be downloaded directly from the release page.

## Checklist before every release
- [ ] `versionCode` increased, `versionName` updated
- [ ] `CHANGELOG.md` and `docs/release-notes/vX.Y.Z.md` written
- [ ] `build-release.ps1` passed (tests, lint, signature verification)
- [ ] Certificate SHA-256 matches the fingerprint recorded in [SIGNING.md](SIGNING.md)
- [ ] Device checklist passed and recorded
- [ ] No secrets in `git status` / `git diff --cached`
