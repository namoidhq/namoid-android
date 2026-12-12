package `in`.namoid.sample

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
        val api = intent.getStringExtra("apiUrl")
        if (issuer == null || client == null || project == 0L || api == null) {
            setContent { Text("Launch with issuer, clientId, projectNumber and apiUrl. These are public integration settings; see README.") }
            return
        }
        val sdk = NamoId(this, URI(issuer), client, setOf("${URI(api).scheme}://${URI(api).authority}"))
        val integrity = PlayIntegrity(this, project)
        val passkeys = NativePasskeys(this)
        val actions = listOf("phone.send", "phone.verify", "totp.begin_enrollment", "totp.activate", "totp.verify", "recovery_code.verify", "passkey.begin", "passkey.verify", "profile.submit", "consent.decide")
        setContent {
            var interaction by remember { mutableStateOf<Interaction?>(null) }
            var signedIn by remember { mutableStateOf(sdk.hasSession()) }
            var busy by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<String?>(null) }
            var apiResult by remember { mutableStateOf("") }
            val scope = rememberCoroutineScope()
            fun run(operation: suspend () -> Unit) { scope.launch {
                busy = true; error = null
                try { operation() } catch (failure: Exception) {
                    error = (failure as? NamoIdException)?.code ?: "authentication_failed"
                    interaction = runCatching { sdk.resume() }.getOrNull()
                } finally { busy = false }
            } }
            LaunchedEffect(Unit) { interaction = runCatching { sdk.resume() }.getOrNull() }
            Column {
                if (signedIn) {
                    Text("Signed in")
                    Button(enabled = !busy, onClick = { run { apiResult = sdk.authenticatedRequest(URI(api)).toString() } }) { Text("Call protected API") }
                    Text(apiResult)
                    Button(enabled = !busy, onClick = { run { sdk.logout(); signedIn = false; interaction = null } }) { Text("Sign out") }
                } else if (interaction == null) {
                    Button(enabled = !busy, onClick = { run {
                        val payload = sdk.startPayload("native_code", actions, sdk.attestationChallenge(), redirectUri = "in.namoid.sample:/callback", resource = intent.getStringExtra("resource"))
                        interaction = sdk.start(payload, integrity.tokenFor(payload))
                    } }) { Text("Sign in") }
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
                        signedIn = result.optString("status") == "signed_in"
                    } })
                }
            }
        }
    }
}
