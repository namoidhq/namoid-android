# NamoID Android

Standalone Kotlin/Gradle project staged in this checkout for review. It can be moved
unchanged into a dedicated `namoid-android` repository; no remote repository or package
has been created/published. Minimum Android API 28. Production-only HTTPS issuers.

Modules: `sdk` (coroutines, Keystore ES256 DPoP, encrypted credentials, Integrity,
Credential Manager and Chrome verified messaging), `ui` (optional Compose screens),
`sample-native` and `sample-twa`.

Build using JDK 17, Android SDK 36 and Gradle 8.11.1:

```sh
./gradlew :sdk:assembleDebug :ui:assembleDebug :sample-native:assembleDebug :sample-twa:assembleDebug
```

The included wrapper pins Gradle 8.11.1. Samples
are integration harnesses, not release-ready product UI. Configure your own application
IDs, signing keys, OAuth client and Digital Asset Links before Play distribution.

Create `NamoId(context, URI(issuer), clientId, allowedApiOrigins)`, `PlayIntegrity`
using your linked Cloud project number, and `NativePasskeys`. Obtain an attestation
challenge, build `startPayload`, obtain Integrity for that exact payload and call
`start`. Dispatch only `allowedActions`; preserve version and idempotency keys across
retries. `phone.send` requires a new action-bound challenge/verdict for a new send.
Never add attestation fields or mutate a payload after hashing it.

`complete` exchanges native codes with the original PKCE verifier and validates
issuer/audience/nonce/signature before storing tokens. Registered callback matching
remains mandatory even though the code returns through the API. Include `offline_access`
for durable sessions; an optional registered API resource is repeated on exchange and
refresh. `authenticatedRequest` signs requests only to allowlisted HTTPS origins.
`refresh` explicitly renews; API helpers renew near expiry. Operations serialize refresh
and transfer. Network ambiguity/terminal renewal failure clears local state and requires
fresh authentication rather than retrying the same refresh credential.

`startWebTransfer` accepts the BFF-created PAR reference and never exports native tokens.
For onboarding, finish a `web_authorization` interaction, launch `TwaHandoff`, then
`bindWebRequest` and complete the destination's remaining steps. Call
`authorizationReady` for the exact reference on the same Chrome session. Close the bridge
on Activity disposal. Chrome failure must fail the handoff; do not fall back to URLs
containing credentials. TWA needs verified `use_as_origin` and `handle_all_urls` links.

Sample launch extras (public configuration only):

- Native: `issuer`, `clientId`, `projectNumber`, `apiUrl`, optional `resource`.
- TWA: `issuer`, `clientId`, `projectNumber`, `webClientId`, `webUrl` (bootstrap page).
  A persisted native session uses the transfer path; otherwise it runs onboarding.

The SDK writes AES-GCM credentials atomically under `Context.noBackupFilesDir`; encryption
and proof keys are separate Keystore keys, independent of passkey credentials. Missing
restored keys discard local credentials and require fresh authentication. Never log
interaction JSON, passkey options, recovery codes, tokens or Integrity verdicts. Observe
server expiry when restoring a journey. `logout` attempts server revocation, then removes
local credentials; surface failed server revocation to the user/operations.

Local builds do not qualify real Play Integrity, Credential Manager or Chrome/TWA
behavior. See [architecture and rollout](../../docs/architecture/android-authentication.md).
