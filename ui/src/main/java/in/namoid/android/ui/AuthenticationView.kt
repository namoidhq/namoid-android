package `in`.namoid.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import `in`.namoid.android.Interaction
import org.json.JSONObject
import org.json.JSONArray

/** Native screen primitive. Dispatch performs attestation and errors in the host ViewModel. */
@Composable
fun AuthenticationView(interaction: Interaction, busy: Boolean, error: String?, dispatch: (String, JSONObject) -> Unit, complete: () -> Unit) {
    var phone by remember(interaction.id) { mutableStateOf("") }
    var code by remember(interaction.id) { mutableStateOf("") }
    Column {
        Text("Sign in")
        error?.let { Text(it) }
        if ("phone.send" in interaction.allowedActions) {
            OutlinedTextField(phone, { phone = it }, label = { Text("Mobile number") })
            Button(enabled = !busy, onClick = { dispatch("phone.send", JSONObject().put("phone", phone)) }) { Text("Send code") }
        }
        for (action in listOf("phone.verify", "totp.verify", "totp.activate", "recovery_code.verify")) {
            if (action in interaction.allowedActions) {
                OutlinedTextField(code, { code = it }, label = { Text(if (action == "recovery_code.verify") "Recovery code" else "Verification code") })
                Button(enabled = !busy, onClick = { dispatch(action, JSONObject().put("code", code)) }) { Text("Verify") }
            }
        }
        if ("totp.begin_enrollment" in interaction.allowedActions) Button(enabled = !busy, onClick = { dispatch("totp.begin_enrollment", JSONObject()) }) { Text("Set up authenticator") }
        if ("passkey.begin" in interaction.allowedActions) Button(enabled = !busy, onClick = { dispatch("passkey.begin", JSONObject()) }) { Text("Use a passkey") }
        interaction.authenticatorUri?.let { Text("Add this account to your authenticator: $it") }
        if (interaction.recoveryCodes.isNotEmpty()) {
            Text("Save these recovery codes in a safe place.")
            interaction.recoveryCodes.forEach { Text(it) }
        }
        if ("profile.submit" in interaction.allowedActions) {
            var fields by remember(interaction.id) { mutableStateOf(mapOf<String, String>()) }
            var accepted by remember(interaction.id) { mutableStateOf(false) }
            val missing = interaction.presentation.optJSONArray("missing_fields")
            for (index in 0 until (missing?.length() ?: 0)) {
                val name = missing!!.getString(index)
                if (name != "tos") OutlinedTextField(fields[name] ?: "", { fields = fields + (name to it) }, label = { Text(name.removePrefix("custom:").replace('_', ' ')) })
            }
            if ((0 until (missing?.length() ?: 0)).any { missing!!.getString(it) == "tos" }) {
                Text("Terms: ${interaction.presentation.optString("terms_url")}")
                Button(onClick = { accepted = !accepted }) { Text(if (accepted) "Terms accepted" else "Accept terms") }
            }
            Button(enabled = !busy, onClick = {
                val payload = JSONObject(); val custom = JSONObject()
                fields.forEach { (name, value) ->
                    val type = interaction.presentation.optJSONObject("field_descriptors")?.optJSONObject(name)?.optString("type")
                    val converted: Any = when (type) {
                        "number" -> value.toDoubleOrNull() ?: JSONObject.NULL
                        "boolean" -> when (value.lowercase()) { "true" -> true; "false" -> false; else -> JSONObject.NULL }
                        "string_array" -> JSONArray(value.split(',').map { it.trim() }.filter { it.isNotEmpty() })
                        "object" -> runCatching { JSONObject(value) }.getOrElse { JSONObject() }
                        else -> value
                    }
                    if (name.startsWith("custom:")) custom.put(name.removePrefix("custom:"), converted)
                    else payload.put(when (name) { "full_name" -> "name"; "date_of_birth" -> "birthdate"; else -> name }, converted)
                }
                if (custom.length() > 0) payload.put("custom_attributes", custom)
                payload.put("tos_accepted", accepted)
                dispatch("profile.submit", payload)
            }) { Text("Save profile") }
        }
        if ("consent.decide" in interaction.allowedActions) {
            Text("Allow access: ${interaction.presentation.optJSONArray("scopes")}")
            if (!interaction.presentation.isNull("resource")) {
                Text("Requested API: ${interaction.presentation.getString("resource")}")
            }
            Button(enabled = !busy, onClick = { dispatch("consent.decide", JSONObject().put("allow", true)) }) { Text("Allow") }
            Button(enabled = !busy, onClick = { dispatch("consent.decide", JSONObject().put("allow", false)) }) { Text("Decline") }
        }
        if ("complete" in interaction.allowedActions && "passkey.begin" in interaction.allowedActions) Button(enabled = !busy, onClick = { dispatch("passkey.begin", JSONObject().put("purpose", "enroll")) }) { Text("Create a passkey") }
        if ("complete" in interaction.allowedActions) Button(enabled = !busy, onClick = complete) { Text("Continue") }
    }
}
