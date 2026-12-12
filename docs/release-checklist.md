# Release and qualification checklist

Repository extraction does not make this SDK production-supported. No remote registry
publisher, release tag or production feature enablement is configured by this
migration. The project-local Maven repository uses development snapshot coordinates
only; this does not establish a public namespace reservation or supported release.

## Engineering checks

- Build both AARs and both sample APKs with the pinned wrapper/JDK/Android SDK.
- Verify the local Maven repository includes AARs, sources, POM/module metadata
  and the Compose publication depends on the core SDK snapshot.
- Run `scripts/check.sh` and retain lint reports. JVM tasks with no test sources
  are not evidence of behavioral coverage; add Android-specific automated tests
  as the public SDK contract is stabilized.
- Run the backend native/security acceptance suite against the intended protocol
  version, including refresh replay, consent, API audiences and linked revocation.
- Exercise the BFF transaction store, callback verification, account-switch
  confirmation/cancellation and pending-candidate cleanup with customer integration.
- Review API compatibility, coroutine cancellation, errors, process restoration,
  logging redaction and dependency/security scanning before assigning support status.

## Real-device and operational acceptance

- Real Google Play-installed builds: Integrity verdicts and version enforcement.
- Android 9+ device/process restart, lost keys, backup restoration and upgrades.
- Play signing/certificate rotation, Credential Manager and passkey providers.
- SMS delivery and uncertain-send reconciliation on the configured India route;
  resend, aggregate attempt, spend and human-verification controls.
- All three flows: native API session, onboarding-only TWA, durable native-to-TWA.
- Chrome origin/session/navigation races, parallel launches and account conflicts.
- Parent logout/expiry/replay, child refresh and revocation/code-exchange races.
- Dependency outages, hooks/policy changes, operational alerts and approved pilot.
- Independent security review and documented acceptance from the design partner.

## Packaging and publishing

- Agree release versions and verify ownership of the chosen Maven namespace.
- Publish core and Compose artifacts with sources, API documentation, POM metadata,
  license and transitive dependencies. Do not publish a bare AAR as a complete SDK.
- Add a separate, manually dispatched workflow protected by a GitHub environment
  and required review. Restrict signing/registry credentials to that workflow;
  use supported short-lived authentication where the registry supports it.
- Pull-request CI must have no production AWS, registry or signing authority.
- Pin reviewed CI action commits and verify Gradle distribution/wrapper integrity.
- Document installation, compatibility, support policy, provenance, migration and
  known limitations; keep samples and public docs aligned with the released version.
- Publish only the status that passed qualification. Do not remove the unpublished
  status merely because the build workflow passes or a GitHub artifact exists.
