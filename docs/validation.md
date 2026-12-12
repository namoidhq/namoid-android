# Local extraction validation

Validated on 2026-12-12 with JDK 17, Android Platform 36 and the pinned Gradle
8.11.1 wrapper. No remote SDK publication or production feature enablement.

| Check | Result |
|---|---|
| `scripts/check.sh` | Passed; debug builds, lint and local release publications |
| Core and Compose AARs | Debug/release outputs built |
| Native and TWA samples | Both debug APKs built |
| Android lint | Zero errors across all four modules; 13 warnings retained |
| JVM unit-test tasks | `NO-SOURCE`; no Android behavioral test coverage claimed |
| Local Maven publication | Both snapshots include AAR, sources, POM and Gradle module metadata |
| Compose dependency metadata | Resolves `in.namoid:android:0.1.0-SNAPSHOT` transitively |
| Independent consumer | Separate Android/Compose library compiled against only the local Compose snapshot plus Compose runtime; core SDK and UI APIs resolved |
| GitHub workflow | `actionlint` passed; read-only GitHub permissions, no production credentials |
| Wrapper | JAR matches Gradle's published SHA-256; distribution checksum pinned |
| Import | All 23 tracked source files imported; SDK-only Git history preserved; existing legal/security files retained |

Lint warnings include dependency-update notices, the exported AndroidX
PostMessageService, sample backup/icon configuration and a Kotlin convenience
suggestion. These were not suppressed. Review them as part of the release and
real-device qualification checklist; a warning-free lint baseline has not been
claimed.

No Play Integrity, SMS, device passkey, real Chrome/TWA or operational outage
qualification was performed by this extraction. Backend acceptance results and
protocol implementation remain in `idp`. See [release gates](release-checklist.md).
