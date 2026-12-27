# Google Play distribution

Status: **not published.** This document prepares the code and listing material.
Publishing itself still needs the account owner's decisions and actions listed
at the bottom; nothing here claims the app is on Google Play.

## Play build variant

The `play` build type derives from `release` (same R8 optimization, same
signing config resolution, same `applicationId` `id.vern.xgram`, same
versionName/versionCode as every other variant). It differs in exactly the
ways Play policy requires:

- `app/src/play/AndroidManifest.xml` removes
  `android.permission.REQUEST_INSTALL_PACKAGES` and
  `android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION`, and removes the
  `.update.UpdateInstallReceiver` receiver.
- `AppUpdate.inAppUpdatesEnabled("play")` is `false`, so the in-app updater
  (Telegram channel + GitHub artifacts check, APK download, package install)
  never starts, manual checks return immediately, and the settings update
  section is hidden. Direct `release`/`beta` builds keep self-update.
- Updates for Play installs come from Google Play only.

Build the upload bundle (Android App Bundle, ABI/density/language splits
enabled in `app/build.gradle.kts`):

```sh
./gradlew :app:bundlePlay
# output: app/build/outputs/bundle/play/app-play.aab
```

Signing uses the existing `RELEASE_*` entries in `local.properties`
(`RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
`RELEASE_KEY_PASSWORD`). For Play this key becomes the **upload key** when
Play App Signing is enrolled; Google holds the app signing key. Losing the
upload key requires a reset request to Google, so back it up before the
first upload.

Push: the bundle includes Firebase Cloud Messaging and UnifiedPush. A
`google-services.json` for package `id.vern.xgram` must be present at build
time for FCM to work in the Play build (the google-services Gradle plugin is
only applied when that file exists).

## Early builds (testing tracks)

"Early builds" on Play means testing tracks, not a separate app:

1. **Internal testing** — up to 100 testers by email, available within
   minutes, no review. Use for smoke-testing each upload.
2. **Closed testing** — named tester lists or Google Groups; new personal
   developer accounts must run a closed test with at least 12 testers opted
   in for 14 continuous days before production access is granted.
3. **Open testing** — anyone with the link can join; the listing shows a
   "early access" badge. This is the public early-builds channel.
4. **Production** — staged rollout percentage per release.

Promote the same AAB between tracks; do not rebuild per track. Testers on a
testing track receive that track's builds through Play, so the Play variant
needs no self-update mechanism at any stage. The existing direct-download
`beta` build type (GitHub artifacts / Telegram channel) stays as the
non-Play early channel.

Version codes must increase with every upload to any track. The current
versionCode is shared across variants and is only changed by the project
owner; decide the first Play versionCode before uploading, because a code
used on a testing track cannot be reused for production.

## Store listing

Fastlane metadata lives in `fastlane/metadata/android/en-US/`
(`title.txt`, `short_description.txt`, `full_description.txt`), taken from
the README and the app's own description string ("Unofficial Telegram
client"). Screenshots already in the repo: `documents/1.png` …
`documents/4.png`; Play needs at least 2 phone screenshots, a 512×512 icon
(`documents/monogram.png` is the source artwork; export at 512×512), and a
1024×500 feature graphic, which does not exist yet.

The listing must keep the "unofficial" wording: this is a third-party
Telegram client, not affiliated with Telegram. Do not use Telegram's logo
or imply endorsement.

## Data safety form (from the code, verify before submitting)

- **No analytics or crash-reporting SDK** is in the dependency graph
  (no Firebase Analytics, no Crashlytics). Firebase is used for Cloud
  Messaging only; UnifiedPush is an alternative push transport chosen by
  the user.
- **Account data**: phone number and Telegram account data are sent to
  Telegram's servers to operate the account (MTProto). Messages, photos,
  videos, files, and voice content the user sends go to Telegram and the
  recipients the user chooses. This is data shared with a third party
  (Telegram) for app functionality.
- **Location**: `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION` are used
  when the user shares their current location in a chat; the coordinates go
  to Telegram as part of that message.
- **Camera / media**: `CAMERA` (settings QR scan, photo capture) and
  `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / visual-user-selected access
  files the user picks to send. No `READ_CONTACTS`, no `RECORD_AUDIO`
  permission is declared.
- **Push token**: the FCM registration token is shared with Google/Firebase
  to deliver notifications; with UnifiedPush, the endpoint goes to the
  distributor the user installed.
- **Encryption in transit**: cleartext traffic is disabled
  (`usesCleartextTraffic=false`); Telegram traffic uses MTProto.
- **Backup**: `allowBackup=false` and the backup/data-extraction rules
  exclude every domain, so app data is not included in cloud backup or
  device transfer.
- **Data deletion**: there is no in-app account-deletion flow in the code
  today. Play requires a deletion path (in-app and/or a web URL) for apps
  with account creation. Telegram accounts are deleted through Telegram;
  before submitting, either add an in-app path or publish a deletion
  instructions URL and declare it in the form. This is an open blocker.

## Privacy policy

Play requires a publicly reachable privacy policy URL. None exists in this
repo. The policy must cover, at minimum: Telegram as the service the data
goes to, FCM/UnifiedPush push tokens, location sharing, media access, the
absence of analytics/ads, and how to delete the account/data. Write it from
the data-safety facts above, host it at a stable URL, and put that URL in
the listing and in the app if Play review asks.

## Still needed from the account owner (publication blockers)

1. A Google Play developer account (registration fee, identity
   verification) — only the owner can create and own it.
2. Decision: publish under `applicationId` `id.vern.xgram` (permanent once
   published) or a different id.
3. Upload key: confirm the existing release keystore becomes the Play
   upload key, enroll in Play App Signing, back the key up.
4. `google-services.json` for `id.vern.xgram` in the Play build, or accept
   FCM being absent there.
5. Privacy policy URL (write + host) and an account-deletion path/URL.
6. First Play versionCode decision, then a versionCode bump per upload
   (owner-only change in this project).
7. Feature graphic (1024×500), 512×512 icon export, screenshot selection,
   content-rating questionnaire, target-audience declaration, and the
   closed-testing requirement for new personal accounts.
8. Review: Google reviews the first submission and each production
   release; a third-party Telegram client should expect questions about
   impersonation/branding, so keep "unofficial" prominent.
