# Releasing Wellbeing shim

Pushing a tag `v<versionName>` runs `.github/workflows/release.yml`: unit tests, signed release APK, GitHub release with `WellbeingShim-<version>.apk` and generated notes.

## One-time setup

The release keystore is `~/wellbeing-shim-release.jks` (alias `shim`), with its password in `wellbeing-shim-release.jks.password.txt` beside it. Back up both files somewhere safe. Losing either means installed copies can never be updated.

Add the repository secrets. The `origin` remote uses the `xero` SSH alias, so `gh` cannot infer the repo: pass `-R`.

```
gh auth login
base64 -w0 ~/wellbeing-shim-release.jks | gh secret set RELEASE_KEYSTORE_BASE64 -R xeropresence/WellbeingShim
gh secret set RELEASE_KEYSTORE_PASSWORD -R xeropresence/WellbeingShim   # prompts for the value
gh secret set RELEASE_KEY_ALIAS -R xeropresence/WellbeingShim -b shim
gh secret set RELEASE_KEY_PASSWORD -R xeropresence/WellbeingShim        # same as the keystore password
```

PowerShell equivalent for the first one:

```
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\wellbeing-shim-release.jks")) | gh secret set RELEASE_KEYSTORE_BASE64 -R xeropresence/WellbeingShim
```

Without `gh`: run `scripts\print-release-secrets.bat`, then add each secret it prints at github.com/xeropresence/WellbeingShim → Settings → Secrets and variables → Actions → New repository secret. It copies the base64 to the clipboard.

## Each release

1. In `app/build.gradle.kts`, raise `versionCode` and set `versionName` (e.g. `1.3.0`).
2. Commit, then tag and push:

   ```
   git tag v1.3.0
   git push && git push --tags
   ```

The workflow fails if the tag is not exactly `v` + `versionName`, or if `RELEASE_KEYSTORE_BASE64` is missing.

## Signed build on this machine

Needs JDK 21 and the Android SDK, with `ANDROID_HOME` set.

```
RELEASE_KEYSTORE=/path/to/wellbeing-shim-release.jks RELEASE_KEYSTORE_PASSWORD=... RELEASE_KEY_ALIAS=shim RELEASE_KEY_PASSWORD=... ./gradlew :app:assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`. Without those variables the release APK is unsigned.
