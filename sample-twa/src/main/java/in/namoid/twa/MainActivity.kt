package `in`.namoid.twa

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import `in`.namoid.android.*
import `in`.namoid.android.ui.AuthenticationView
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val issuer = intent.getStringExtra("issuer")
        val client = intent.getStringExtra("clientId")
        val project = intent.getLongExtra("projectNumber", 0)
        val api = intent.getStringExtra("webUrl")
        val target = intent.getStringExtra("webClientId")
        if (issuer == null || client == null || project == 0L || api == null || target == null) {
            setContent { Text("Launch with issuer, clientId, projectNumber, webClientId and webUrl. These are public integration settings; see README.") }
            return
        }
        val sdk = NamoId(this, URI(issuer), client, setOf("${URI(api).scheme}://${URI(api).authority}"))
        val integrity = PlayIntegrity(this, project)
        val passkeys = NativePasskeys(this)
        val actions = listOf("phone.send", "phone.verify", "totp.begin_enrollment", "totp.activate", "totp.verify", "recovery_code.verify", "passkey.begin", "passkey.verify", "profile.submit", "consent.decide")
        setContent {
            var interaction by remember { mutableStateOf<Interaction?>(null) }
            var signedIn by remember { mutableStateOf(false) }
            var busy by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<String?>(null) }
            var bridge by remember { mutableStateOf<TwaHandoff?>(null) }
            var boundRequest by remember { mutableStateOf<String?>(null) }
            DisposableEffect(Unit) { onDispose { bridge?.close() } }
            val scope = rememberCoroutineScope()
            fun run(operation: suspend () -> Unit) { scope.launch {
                busy = true; error = null
                try { operation() } catch (failure: Exception) {
                    error = (failure as? NamoIdException)?.code ?: "authentication_failed"
                    interaction = runCatching { sdk.resume() }.getOrNull()
                } finally { busy = false }
            } }
            LaunchedEffect(Unit) { interaction = runCatching { sdk.resume() }.getOrNull() }
            fun openWeb() {
                val bootstrap = android.net.Uri.parse(api)
                val origin = bootstrap.buildUpon().path(null).query(null).fragment(null).build()
                bridge?.close()
                bridge = TwaHandoff(this@MainActivity, origin, bootstrap, onRequest = { reference -> run {
                    boundRequest = reference
                    interaction = if (interaction == null && sdk.hasSession()) sdk.startWebTransfer(reference, actions)
                        else sdk.bindWebRequest(requireNotNull(interaction), reference)
                    if ("complete" in interaction!!.allowedActions) {
                        val approved = sdk.complete(interaction!!)
                        if (approved.optString("status") == "authorization_ready") {
                            bridge?.authorizationReady(reference)
                            interaction = null
                            boundRequest = null
                        }
                    }
                } }, onFailure = { error = it })
                bridge!!.launch()
            }
            Column {
                if (interaction == null && (signedIn || sdk.hasSession())) {
                    Text("Native session available")
                    Button(enabled = !busy, onClick = { openWeb() }) { Text("Open authenticated web content") }
                    Button(enabled = !busy, onClick = { run { sdk.logout(); signedIn = false; interaction = null } }) { Text("Sign out") }
                } else if (interaction == null) {
                    Button(enabled = !busy, onClick = { run {
                        val payload = sdk.startPayload("web_authorization", actions, sdk.attestationChallenge(), targetClientId = target)
                        interaction = sdk.start(payload, integrity.tokenFor(payload))
                    } }) { Text("Onboard directly to web") }
                    Button(enabled = !busy, onClick = { run {
                        val payload = sdk.startPayload("native_code", actions, sdk.attestationChallenge(), redirectUri = "in.namoid.twa:/callback")
                        interaction = sdk.start(payload, integrity.tokenFor(payload))
                    } }) { Text("Sign in natively, then open web") }
                    error?.let { Text(it) }
                } else {
                    AuthenticationView(interaction!!, busy, error, dispatch = { action, input -> run {
                        val payload = sdk.actionPayload(interaction!!, action, input, challenge = if (action == "phone.send") sdk.attestationChallenge() else null, idempotencyKey = UUID.randomUUID().toString())
                        interaction = sdk.advance(interaction!!, payload, if (action == "phone.send") integrity.tokenFor(payload) else null)
                        if (action == "passkey.begin") {
                            val enrolling = input.optString("purpose") == "enroll"
                            val credential = if (enrolling) passkeys.register(this@MainActivity, interaction!!.publicKeyOptions!!) else passkeys.authenticate(this@MainActivity, interaction!!.publicKeyOptions!!)
                            interaction = sdk.advance(interaction!!, sdk.actionPayload(interaction!!, "passkey.verify", JSONObject().put("credential", credential).apply { if (enrolling) put("purpose", "enroll") }))
                        }
                    } }, complete = { run {
                        val result = sdk.complete(interaction!!)
                        when (result.optString("status")) {
                            "signed_in" -> { signedIn = true; interaction = null }
                            "verified" -> openWeb()
                            "authorization_ready" -> {
                                bridge?.authorizationReady(requireNotNull(boundRequest))
                                interaction = null
                                boundRequest = null
                            }
                        }
                    } })
                }
            }
        }
    }
}
