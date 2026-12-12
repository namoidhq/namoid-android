# Import provenance

The Android source originated in `PolyMindsLabs/idp` under
`sdks/namoid-android`. The local extraction used `git subtree split` and imported
the SDK-only history into this repository alongside its existing governance
history. No backend tree, secrets, build output or local SDK configuration was
copied. The existing license, code of conduct and security policy were retained.

Original source commit: `ceefff29`.
Filtered SDK history: `e585f73b608b692119824a0512510c7935df0b7b`.

`import-manifest.json` records SHA-256 digests of the tracked source files at
extraction. Subsequent changes to documentation, build checks and samples belong
to this repository. Historical backend validation results remain in
`idp/docs/architecture/android-authentication-validation.md` and do not imply
device or production qualification.

This repository is now the sole maintained Android source. The backend repository
retains the authentication engine, migrations, protocol/security tests. JavaScript/Next.js helpers now live in
`namoidhq/namoid-js/packages/native-web`, and Python helpers in the existing
`namoidhq/namoid-python` SDK as `namoid.dpop`. Do not reintroduce a second Android
source copy under `idp/sdks`.
