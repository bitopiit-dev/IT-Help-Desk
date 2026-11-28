# CLAUDE.md — BGL-IT Help (IT-Help-Desk)

Repo-level overlay for the org dev-workflow standard. Where this file and the org standard disagree, this file wins, except on security and credentials.

## Stack

- **Type:** app (Android, sideloaded APK; GitHub Releases for distribution)
- **App:** Kotlin 2.1, Jetpack Compose (Material 3), Hilt + KSP, Navigation Compose, WorkManager
- **Backend:** Firebase Auth + Firestore on the Spark (free) plan. Optional Cloud Function in `functions/` (TypeScript, Blaze plan only)
- **Build:** Gradle 8.9 wrapper, AGP 8.7, JDK 17, version catalog in `gradle/libs.versions.toml`
- **IDs:** `applicationId` = `com.bitopibd.bglithelpdesk`; Kotlin namespace/package = `com.company.ithelpdesk` (do not rename either)

## Layout

```
app/src/main/java/com/company/ithelpdesk/
  domain/        models, repository interfaces, pure logic (SLA, workflow, ticket numbers) — no Android/Firebase imports
  data/          Firestore/Auth repository implementations, notifications, session
  ui/            Compose screens: auth/, user/, admin/, ticket/, shared/, components/, theme/
  di/            Hilt modules
app/src/test/          JVM unit tests (domain logic, form logic)
app/src/androidTest/   Compose UI tests (device/emulator)
firestore.rules, firestore.indexes.json   the deployed rules and indexes (only copy)
rules-tests/     Firestore rules tests (emulator)
functions/       optional push-notification Cloud Function
scripts/         audit-security.sh, ci/ helpers
docs/            ARCHITECTURE.md, deployment.md (release + rollback)
.github/         CI, release workflow, Dependabot, PR template
```

## Commands

```bash
./gradlew testDebugUnitTest          # unit tests (JVM)
./gradlew assembleDebug              # debug APK
./gradlew lintDebug                  # Android Lint
./gradlew connectedAndroidTest       # Compose UI tests, needs a device/emulator
cd rules-tests && npm install && npm test        # rules tests, needs Java + firebase-tools
cd functions && npm ci && npm run build          # function type-check
./scripts/audit-security.sh          # secret scan + npm audit, before every release
git config core.hooksPath .githooks  # once per clone: commit-msg checks
```

## Rules for this repo

- **No secrets in git.** Signing credentials live in `keystore.properties` (gitignored) or CI secrets; `app/google-services.json` is gitignored. Never put a password, key or token in `build.gradle.kts`, code, docs or tests.
- **No build outputs in git.** APK/AAB go to GitHub Releases via a `v*` tag (see `docs/deployment.md`). The only exception is the root `BGL-IT_Help.apk`, kept until the old printed QR codes are retired.
- **Domain logic stays pure** and gets a unit test in `app/src/test` (status workflow, SLA, numbering, notification rules).
- **Firestore rules changes** need a matching test in `rules-tests/rules.test.mjs`, and must keep accepting writes from the oldest app version still installed. Deploy rules before releasing an app that depends on them.
- **UI changes** need a Compose UI test in `app/src/androidTest` (org E2E rule for apps with UX).
- **Spark plan:** no Cloud Storage or paid-only features in the app's required path. Anything that needs Blaze stays optional.
- **Releases:** bump `versionCode` and `versionName`, update `CHANGELOG.md`, tag `v<versionName>`.
- Commits: `<type>(scope): description (#issue)`, `Closes #N` in the body when it resolves the issue, no AI co-author trailers. One mutation per Bash call.

## Known gaps (tracked for follow-up)

- Android Lint runs in CI but does not block yet; clean the first report or commit a `lint-baseline.xml`, then remove `continue-on-error`.
- Old APKs are still in git history; shrinking the clone needs a coordinated `git filter-repo`.
- Cloud Function: 9 moderate npm advisories remain until `firebase-admin` 13+.
