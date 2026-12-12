# NamoID Android SDK

[![CI](https://github.com/namoidhq/namoid-android/actions/workflows/ci.yml/badge.svg)](https://github.com/namoidhq/namoid-android/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](./LICENSE)

Kotlin SDK, optional Compose authentication UI and sample applications for NamoID
Customer Identity. This repository is the canonical source for Android code
previously staged under `idp/sdks/namoid-android`.

**Status: unpublished development SDK; not production-qualified.** Local builds
and backend acceptance tests do not qualify real Play Integrity, SMS delivery,
Credential Manager or Chrome/TWA behavior. Native features require server-side
approval and enablement. No registry release or production support is promised.

## Modules and flows

| Module | Purpose |
|---|---|
| `sdk` | Native interaction client, Keystore ES256 DPoP, encrypted credentials, refresh/logout, Play Integrity, passkey and verified Chrome messaging adapters |
| `ui` | Optional Compose screens for server-required authentication actions |
| `sample-native` | Native sign-in followed by a DPoP-protected API request |
| `sample-twa` | Native onboarding to a web-only session, or native sign-in followed by a separate web grant |

Android 9 / API 28 is the minimum. Issuers and API destinations must use HTTPS.
The initial qualification scope is approved Google Play-distributed India clients
with Chrome for TWA completion. Social/federated native UI and a dedicated hosted
Android AppAuth reference are outside this SDK delivery.

## Build and check

Use JDK 17 and Android SDK Platform 36 with Build Tools 35.0.0. The committed
wrapper pins Gradle 8.11.1 and verifies its distribution checksum.

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 17) # macOS; use your JDK 17 on Linux
export ANDROID_HOME="$HOME/Library/Android/sdk" # or your local SDK installation
./scripts/check.sh
```

The check builds both libraries and samples, runs Android lint and available JVM
unit-test tasks. It does not run device qualification. Build outputs live under
each module's `build/outputs/`; CI retains unsigned library AARs, debug sample APKs
and lint reports for review. The check also packages release variants and sources
into the project-local `build/maven-repository/`, with POM and Gradle module metadata.
These are development artifacts. Debug sample builds are not Play-qualified releases.

For source integration, include `sdk` and optionally `ui` as local Gradle modules;
the samples demonstrate `implementation(project(":sdk"))` and `project(":ui")`.
For a separate app, build the local Maven repository with `./scripts/check.sh`, then
add its absolute path to the app's dependency repositories:

```kotlin
repositories {
    google()
    mavenCentral()
    maven { url = uri("/absolute/path/to/namoid-android/build/maven-repository") }
}
dependencies {
    implementation("in.namoid:android:0.1.0-SNAPSHOT")
    // Optional Compose UI; it depends on the core SDK:
    implementation("in.namoid:android-compose:0.1.0-SNAPSHOT")
}
```

These are **local development coordinates**, not artifacts available on Maven
Central. Use the complete Maven directory so dependency metadata travels with the
AARs. Public namespace verification and registry publication remain release gates.

## Integration

```kotlin
import `in`.namoid.android.NamoId
import java.net.URI

val namoid = NamoId(
    context,
    URI("https://YOUR_INSTANCE_ISSUER"),
    "YOUR_PUBLIC_NATIVE_CLIENT_ID",
    setOf("https://YOUR_API_ORIGIN"),
)
```

Use public configuration only in the app. Keep web client secrets, Play verification
service-account credentials and the BFF's PKCE verifier on their respective servers.
Follow the [integration guide](docs/integration.md) for native sign-in, samples,
renewal/logout and destination-bound TWA authorization.

The backend interaction protocol, migrations and feature gates remain in
[`PolyMindsLabs/idp`](https://github.com/PolyMindsLabs/idp/blob/main/docs/architecture/android-authentication.md).
JavaScript/Next.js handoff helpers are maintained as the private development package
[`@namoidhq/native-web`](https://github.com/namoidhq/namoid-js/tree/main/packages/native-web).
Python request-proof validation is the unreleased `namoid.dpop` module in
[`namoidhq/namoid-python`](https://github.com/namoidhq/namoid-python). Neither was
published by repository extraction; follow their development integration instructions.

## Before a supported release

See the [release checklist](docs/release-checklist.md),
[import provenance](docs/provenance.md), [Contributing guide](CONTRIBUTING.md) and
[security policy](SECURITY.md). Real-device and operational acceptance are required
before changing the status above.

## Links and license

- [NamoID](https://namoid.in) and [documentation](https://docs.namoid.in)
- [Integration examples](https://github.com/namoidhq/namoid-examples)
- [Issues](https://github.com/namoidhq/namoid-android/issues)
- Private security reports: `hello@namoid.in`

[MIT](LICENSE) © PolyMindsLabs Pvt. Ltd.
