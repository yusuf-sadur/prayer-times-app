---
name: remote-release
description: >-
  Build, test, version-bump, tag, and publish signed phone and Wear OS APKs via
  GitHub Actions so the user can update Prayer Companion over the air from their
  phone without a PC or USB connection. Use whenever the user asks to release,
  publish, ship, or test an app change on their phone remotely.
---

# Remote OTA Release Workflow

Use this procedure to ship changes to the user's phone and watch via GitHub
Releases without any PC, USB cable, or local signing keystore.

## Steps

1. **Verify tests and debug builds locally in the cloud VM**:
   ```bash
   ./gradlew :core:test :app:assembleDebug :wear:assembleDebug --no-daemon
   ```
   Ensure all tests pass and both APKs assemble cleanly before bumping versions.

2. **Choose the next version**:
   - Inspect current `versionCode` and `versionName` in `app/build.gradle.kts` and `wear/build.gradle.kts`.
   - Check recent releases with `gh release list --limit 5`.
   - Increment `versionCode` by 1 and choose a strictly higher semver `versionName`.
   - Set **identical** `versionCode` and `versionName` in both `app/build.gradle.kts` and `wear/build.gradle.kts` (because `AppUpdateChecker` compares semver via `compareSemver`, and Wearable Data Layer sync requires matching package/signing).

3. **Commit and push to `main`**:
   - Review `git status` and `git diff` to ensure no secrets, `local.properties`, APKs, or build outputs are staged.
   - Commit all changes on `main` and push:
     ```bash
     git push origin main
     ```

4. **Tag and trigger the signed GitHub Actions release build**:
   ```bash
   git tag v<versionName> && git push origin v<versionName>
   ```
   This triggers `.github/workflows/release.yml`, which runs `:core:test`, builds signed `app-release.apk` and `wear-release.apk` from repository secrets, verifies neither APK is debug-signed, and publishes GitHub Release `v<versionName>`.

5. **Watch the workflow to completion**:
   ```bash
   gh run list --workflow=release.yml --limit 3
   gh run watch <run-id> --exit-status
   ```

6. **Verify the release and polish release notes**:
   - Run `gh release view v<versionName>` and confirm `draft: false`, `prerelease: false`, and both `app-release.apk` and `wear-release.apk` are attached.
   - Update the release body with concise user-facing bullet points (shown in the phone app's "WHAT'S NEW" card):
     ```bash
     gh release edit v<versionName> --notes "- ..."
     ```

7. **Notify the user**:
   - Confirm that `v<versionName>` is live and ready to install on their phone via **Prayer Companion → Settings → Check for updates**.
   - If watch changes were included, mention that `wear-release.apk` is also attached to the GitHub Release page.
