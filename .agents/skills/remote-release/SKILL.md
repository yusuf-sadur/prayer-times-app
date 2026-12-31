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

> **Signing invariant:** ALL releases MUST stay signed with certificate SHA-256
> `D0:A6:A1:BE:FF:93:44:35:F8:BF:FB:BC:EE:6C:F8:34:53:C2:FB:4B:89:A7:52:3F:0A:A7:98:2C:33:FF:03:C2`
> via the `DEBUG_KEYSTORE_BASE64` GitHub Actions secret (matching
> `Kinetix-Fitness-App` and `Prayer Companion` `v1.0.0`–`v1.2.0` on existing
> family devices), so every OTA update installs in-place without uninstalling.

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
   This triggers `.github/workflows/release.yml`, which decodes `DEBUG_KEYSTORE_BASE64`, verifies its SHA-256 matches `D0:A6:A1:BE:FF:93:44:35:F8:BF:FB:BC:EE:6C:F8:34:53:C2:FB:4B:89:A7:52:3F:0A:A7:98:2C:33:FF:03:C2`, writes a temporary `keystore.properties`, runs `:core:test :app:assembleRelease :wear:assembleRelease`, verifies both APK signing certificates with `apksigner`, publishes GitHub Release `v<versionName>`, and cleans up the temporary signing files.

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
   - Confirm that `v<versionName>` is live and ready to install in-place on their phone via **Prayer Companion → Settings → Check for updates** (no uninstall required).
   - If watch changes were included, mention that `wear-release.apk` is also attached to the GitHub Release page.
