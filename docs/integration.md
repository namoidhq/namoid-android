# Android integration guide

This is an unpublished integration candidate. Follow server-side approval and the
[release gates](release-checklist.md) before enabling real customers.

## Configure the applications

1. Register a public Android OAuth client in the intended Customer Identity Instance.
   Configure its exact Android package, Play App Signing certificate, minimum app
   version and callback URI. Require DPoP and the relevant native entitlement.
2. Link the Cloud project and configure Play Integrity verification on the server.
   The app receives the public project number, never a service-account credential.
3. Configure the required factors, profile fields, consent and SMS budgets on the
   server. The SDK dispatches only the actions returned by the interaction API.
4. For TWA, register a separate confidential web client in the same Instance and
   explicitly approve onboarding and/or session transfer from the Android client.
5. Publish the exact Digital Asset Links associations on the issuer and customer
   TWA origin, including Chrome messaging relations and passkey origins as needed.
   Do not add signing certificates merely to bypass a failed verification.

Minimum scope is Android 9+, Google Play distribution, India phone OTP and Chrome
verified messaging. A sideloaded debug APK is useful for layout/build checks but
does not establish that Play Integrity or production signing will succeed.

## Native sign-in

Create `NamoId(context, URI(issuer), clientId, apiOrigins)`, `PlayIntegrity` using
the linked public Cloud project number, and `NativePasskeys`.

1. Get `attestationChallenge()`, then create `startPayload("native_code", ...)` with
   the registered callback, requested scopes and optional API resource.
2. Obtain `PlayIntegrity.tokenFor(payload)` for that exact payload and call `start`.
   Do not mutate it after hashing or add attestation fields to the hashed payload.
3. Present `allowedActions`. For sends/resends, preserve the idempotency key and
   interaction version across retries; obtain fresh action-bound Integrity for a
   new `phone.send`. Let the server decide the next required action.
4. `complete` exchanges the one-time code with the original PKCE verifier and DPoP
   proof, validates issuer/audience/nonce/signature, and stores the native grant.
5. Use `authenticatedRequest` only for allowlisted HTTPS API origins. Request an
   API resource when calling a registered API; a generic shared audience is invalid.

`offline_access` is needed for durable sessions and native-to-web transfer. Calling
`refresh` explicitly renews; authenticated requests also renew near expiry. The SDK
serializes refresh/transfer operations. Ambiguous refresh failures require fresh
authentication instead of retrying a potentially consumed refresh credential.

`resume` restores only an unexpired server interaction with its original proof key.
`cancel` invalidates an interaction. Missing Keystore keys require new authentication.
`logout` attempts server revocation and clears local state; surface revocation failure
to the user/operations. Do not equate local credential removal with confirmed remote
revocation when offline.

## Onboarding and signed-in native-to-TWA access

The web BFF owns its own state, nonce, PKCE verifier and confidential credentials.
It creates an authenticated PAR transaction, protected by a browser-bound HttpOnly
transaction cookie, and exposes its reference through the verified message channel.

For onboarding, start `web_authorization`, complete native verification, launch
`TwaHandoff`, then call `bindWebRequest` for the received reference. Satisfy remaining
destination actions and complete. For an existing native session, call
`startWebTransfer(reference, supportedActions)` instead. Signal `authorizationReady`
only for that exact reference on the same Chrome session. Dispose the bridge with
the Activity. A failed origin/message validation must fail the handoff.

Android receives no web tokens, web secret or BFF verifier. The BFF performs its
ordinary callback/code exchange and creates a separate web session. Account changes
need explicit browser confirmation. Keep the existing web session until successful
replacement; cancellation preserves it. A native parent logout/revocation terminates
dependent transferred grants; a web-only logout does not end the native session.
The pilot BFF must validate its session online on authenticated requests.

Native and web clients identify the same Instance-owned user through `(iss, sub)`.
Do not link accounts across Instances by phone number. This flow does not create
a general issuer SSO cookie or a portable browser-login token.

The web BFF implementation is the private `packages/native-web` development package
in `namoidhq/namoid-js`; it requires the
customer's atomic transaction store, existing token verification/session services,
account-switch UI and cleanup job. It is not a turnkey hosted BFF service.

## Samples

Launch extras contain public integration settings only:

| Sample | Required extras | Registered native callback |
|---|---|---|
| `sample-native` | `issuer`, `clientId`, `projectNumber` (long), `apiUrl`; optional `resource` | `in.namoid.sample:/callback` |
| `sample-twa` | `issuer`, `clientId`, `projectNumber` (long), `webClientId`, `webUrl` | `in.namoid.twa:/callback` for its durable native sign-in |

For example, after installing the configured native sample:

```bash
adb shell am start -n in.namoid.sample.sample/in.namoid.sample.MainActivity \
  --es issuer https://YOUR_INSTANCE_ISSUER \
  --es clientId YOUR_PUBLIC_NATIVE_CLIENT_ID \
  --el projectNumber YOUR_PUBLIC_PROJECT_NUMBER \
  --es apiUrl https://YOUR_API_ORIGIN/me
```

The TWA sample offers onboarding-only and durable native sign-in. Complete durable
sign-in first to exercise transfer from that same app's saved native session. The
two sample applications have separate private storage; never copy credentials
between their sandboxes to simulate a shared session.

Samples are integration harnesses, not release-ready product UI. For Play testing,
use your own application IDs, signing setup and registered certificates. Configure
the bootstrap page at `webUrl` and implement the BFF callback before device testing.

## Credential handling

Credentials use AES-GCM and atomic writes under `Context.noBackupFilesDir`; the
storage key and DPoP proof key are separate Keystore keys. Passkeys remain separate
Credential Manager credentials. Exclude credentials from backups, telemetry, logs
and crash reports. Never put tokens, recovery codes, Integrity verdicts, interactions
or credentials in intents, URLs or messaging payloads.
