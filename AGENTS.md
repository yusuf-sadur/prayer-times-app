# Prayer Companion — Workspace Guidelines

## Modules
- `:core` — Shared JVM prayer calculation logic and unit tests.
- `:app` — Android phone app (`com.prayertimes.app`).
- `:wear` — Wear OS companion app (`com.prayertimes.app`; must match `:app` applicationId and signing certificate for Wearable Data Layer sync).

## PC-less / Remote Phone Workflow
- The owner often develops and tests remotely via Antigravity (including from their phone) with **no PC or USB connection**.
- Never assume a USB-connected phone or run `adb install` in remote cloud sessions.
- Do not expect `keystore.properties` or signing secrets in the cloud VM; official signed APKs are built and published by GitHub Actions (`.github/workflows/release.yml`) using the repository secret `DEBUG_KEYSTORE_BASE64` (matching `Kinetix-Fitness-App`).
- **Signing Certificate Invariant**: ALL releases MUST stay signed with certificate SHA-256 `D0:A6:A1:BE:FF:93:44:35:F8:BF:FB:BC:EE:6C:F8:34:53:C2:FB:4B:89:A7:52:3F:0A:A7:98:2C:33:FF:03:C2` (`DEBUG_KEYSTORE_BASE64`), matching `v1.0.0`–`v1.2.0` on existing family devices so every OTA update installs in-place without uninstalling.

## Verification Commands
- If `local.properties` or `build-tools;36.0.0` is missing, run:
  ```bash
  bash scripts/setup-cloud-env.sh
  ```
- Verify code changes with:
  ```bash
  ./gradlew :core:test :app:assembleDebug :wear:assembleDebug --no-daemon
  ```
- When touching release-only or ProGuard-sensitive code, also run:
  ```bash
  ./gradlew :app:compileReleaseKotlin :wear:compileReleaseKotlin --no-daemon
  ```

## OTA Release Rule
- To ship changes to the user's phone without USB, use the `remote-release` skill (`.agents/skills/remote-release/SKILL.md`):
  1. Bump `versionCode` (+1) and `versionName` (strictly higher semver) identically in both `app/build.gradle.kts` and `wear/build.gradle.kts`.
  2. Commit and push to `main`.
  3. Create and push tag `v<versionName>`.
  4. Wait for the GitHub Actions `Build & Release APKs` workflow to succeed (including SHA-256 fingerprint verification against `D0:A6:A1:BE:FF:93:44:35:F8:BF:FB:BC:EE:6C:F8:34:53:C2:FB:4B:89:A7:52:3F:0A:A7:98:2C:33:FF:03:C2`).
  5. Update the GitHub Release notes so they render clearly in the in-app "WHAT'S NEW" card.
  6. Tell the user to tap **Settings → Check for updates** in Prayer Companion.
