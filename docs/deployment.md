# Deployment and rollback

BGL-IT Help has three parts that ship separately: the Android app, the Firestore rules and indexes, and (optionally) the Cloud Function. Ship them in this order when a change touches more than one: **rules and indexes first, then the app**, so a new app never meets old rules.

## One-time setup

### GitHub secrets (Settings → Secrets and variables → Actions)

| Secret | Value |
|---|---|
| `GOOGLE_SERVICES_JSON` | Contents of the real `app/google-services.json` (plain JSON, or `base64 -w0` of it) |
| `BGL_KEYSTORE_BASE64` | `base64 -w0 app/keystore/release.jks` |
| `BGL_KEYSTORE_PASSWORD` | Keystore password |
| `BGL_KEY_ALIAS` | `bglitdesk` |
| `BGL_KEY_PASSWORD` | Key password |

Keep an offline backup of `release.jks` and its passwords (e.g. the company password manager). If the keystore is lost, existing installs cannot be updated; every user would have to uninstall and reinstall.

### Branch protection on `main`

Require a pull request, require the CI checks (`Android build + unit tests`, `Firestore security rules tests`, `Cloud Functions type-check`, `Secret scan + dependency audit`) to pass, and block force pushes.

### Local signing

Copy `keystore.properties.example` to `keystore.properties` and fill it in. Both that file and `app/keystore/` are gitignored.

## Releasing the Android app

1. In `app/build.gradle.kts`, bump `versionCode` (must always increase) and `versionName`.
2. Add a section to `CHANGELOG.md`.
3. Merge the PR once CI is green.
4. Tag the merge commit and push the tag:
   ```bash
   git switch main
   git pull
   git tag v2.1.3
   git push origin v2.1.3
   ```
5. The **Release** workflow checks the tag matches `versionName`, runs the unit tests, builds and verifies the signed APK and AAB, and publishes a GitHub Release.

Download link for staff (always the newest release):
`https://github.com/bitopiit-dev/IT-Help-Desk/releases/latest/download/BGL-IT_Help.apk`

## Deploying Firestore rules and indexes

```bash
cd rules-tests && npm install && npm test && cd ..
firebase use bglithelpdesk
firebase deploy --only firestore:rules,firestore:indexes
```

Index builds take a few minutes. Rules changes must keep accepting writes from the oldest app version still in use (see the 2.1.1 ticket-number note in `CHANGELOG.md` for an example).

## Deploying the Cloud Function (Blaze plan only)

```bash
./scripts/audit-security.sh
firebase deploy --only functions
```

### Two-factor authentication (2FA)

The app supports authenticator-app (TOTP) 2FA: users enable it in Profile, and sign-in then asks
for the 6-digit code. Firebase requires the project to be upgraded to **Identity Platform** with
**TOTP MFA enabled** (Firebase console → Authentication → Sign-in method → Multi-factor
authentication) before enrollment works. Admins should enable 2FA first.

### Weekly troubleshoot email report

`weeklyTroubleshootReport` emails the last 7 days of ticket/troubleshoot details (summary + CSV)
to **bgl.it@bitopibd.com** every Thursday 19:30 Asia/Dhaka. It needs the Blaze plan and SMTP secrets:

```bash
firebase functions:secrets:set SMTP_HOST
firebase functions:secrets:set SMTP_PORT
firebase functions:secrets:set SMTP_USER
firebase functions:secrets:set SMTP_PASS
firebase functions:secrets:set REPORT_FROM
firebase deploy --only functions
```

## Security audit before every release

`./scripts/audit-security.sh` (gitleaks on the branch's new commits plus `npm audit` for the function). CI runs the same checks on every PR; do not release with a failing `security` job.

## Rollback

### Android app

Android will not install an older `versionCode` over a newer one, so a rollback is a new release of the old code:

1. `git revert <bad-commit>` on a branch (or revert the whole release PR).
2. Bump `versionCode` above the bad release; keep or set a `versionName` such as `2.1.3-1`.
3. Merge and tag as in "Releasing". Users update as normal.
4. On the bad GitHub Release, tick **Set as a pre-release** (or delete it) so `releases/latest` points to the fixed build immediately.

### Firestore rules

Rules are versioned in git. Redeploy the last good version:

```bash
git show <good-commit>:firestore.rules > /tmp/firestore.rules
cp /tmp/firestore.rules firestore.rules
firebase deploy --only firestore:rules
```

Then commit the restored file through a PR so git matches what is live. The Firebase console (Firestore → Rules) also keeps the previous versions and can roll back in one click.

### Cloud Function

Redeploy from the last good commit, or `firebase functions:delete <name>` to stop it; the app works without it (notifications fall back to the in-app and ~15-minute background check).
