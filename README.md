# Rhylotic

A calm, literary app for notes and writing on Android: Markdown notes, folders,
tags, linked notes, search, the Web (a map of linked notes), collections, tasks,
capture and privacy tools. Native Kotlin + Jetpack Compose. No AI, no accounts,
no tracking. The only network use is checking GitHub Releases for updates.

**Install:** download the newest `Rhylotic-N.apk` from
[Releases](../../releases/latest). Later updates can be installed from
Settings → Updates.

Rhylotic replaces Libraries 2. The old app's source is on the
`legacy-libraries2` branch. See `ROADMAP.md` for progress.

## Building
Every push to `main` runs `.github/workflows/build.yml`: unit tests, a minified
release build signed with the key in the `SIGNING_KEYSTORE_B64` /
`SIGNING_PASSWORD` secrets, and a GitHub Release with the APK attached. The
version code is the workflow run number.
