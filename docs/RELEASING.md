# Releasing Cyber Phone

Release packages are built by the "Release Signed APK" GitHub workflow. One run builds
the GitHub APK and the Play bundle from the same commit, checks both, and uploads nothing
if a check fails.

A development PC can build the same packages with
`./gradlew :app:assembleRelease :app:bundleRelease`, once the tools in
[fedimint-web-runtime.md](fedimint-web-runtime.md) are installed.

## Steps

1. Bump `VERSION_NAME` and `VERSION_CODE` in `gradle.properties`. Play accepts each
   version code only once.
2. Add a `## v<VERSION_NAME>` entry to `CHANGELOG.md`, and the Play release notes to
   `fastlane/metadata/android/en-US/changelogs/<VERSION_CODE>.txt` (500 characters at most).
3. Merge to `main`, then rehearse: run the workflow by hand on `main` with the tag left
   empty. It builds and checks everything without publishing.
4. Publish a GitHub release with the tag `v<VERSION_NAME>`. Do not attach an APK: the
   workflow builds it and attaches it with its checksum.
5. Open the workflow run and download the `CyberPhone-v<VERSION_NAME>-play-v<VERSION_CODE>`
   artifact. Upload its `.aab` to Play Console and paste in its `whats-new.txt`.
   GitHub deletes artifacts after 90 days, so keep a copy.

To rebuild the Play bundle of an existing release, run the workflow by hand with its tag
and clear "Attach the APK to the GitHub release of that tag".

## What stops a bad release

- Release builds generate the Fedimint wallet engine, and `verifyReleaseFedimintEngine`
  fails the build if it is still missing from the packaged files.
- `verifyLatestConcentus` fails any release build whose `concentus` is not the latest
  commit. Pass `-PallowOutdatedConcentus` to release with an older one.
- The workflow runs `scripts/check-vulnerable-libraries.py`, which fails when a library in the
  app has a known serious vulnerability. Update the library, or raise it in the `constraints`
  block of `messages/build.gradle.kts` when another library brings it in.
- The workflow then checks the finished APK and bundle: wallet engine, signing
  certificate, version, and that the tag matches the version.
