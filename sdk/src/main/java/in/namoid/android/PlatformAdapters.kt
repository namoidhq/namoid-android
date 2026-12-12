package `in`.namoid.android

import android.app.Activity
import android.content.Context
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import com.google.android.gms.tasks.Task
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.StandardIntegrityManager
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { if (continuation.isActive) continuation.resume(it) }
    addOnFailureListener { if (continuation.isActive) continuation.resumeWithException(it) }
}

/** Must match the API's sorted, UTF-8 JSON serialization exactly. */
fun canonicalPayload(value: Any?): String = when (value) {
    null, JSONObject.NULL -> "null"
    is JSONObject -> value.keys().asSequence().toList().sorted().joinToString(",", "{", "}") { JSONObject.quote(it) + ":" + canonicalPayload(value.get(it)) }
    is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { canonicalPayload(value.get(it)) }
    is String -> JSONObject.quote(value)
    is Boolean, is Number -> value.toString()
    else -> throw IllegalArgumentException("unsupported_json_value")
}

class PlayIntegrity(context: Context, private val projectNumber: Long) {
    private val manager = IntegrityManagerFactory.createStandard(context.applicationContext)
    suspend fun tokenFor(payload: JSONObject): String {
        val provider = manager.prepareIntegrityToken(StandardIntegrityManager.PrepareIntegrityTokenRequest.builder().setCloudProjectNumber(projectNumber).build()).awaitResult()
        return provider.request(StandardIntegrityManager.StandardIntegrityTokenRequest.builder().setRequestHash(sha(canonicalPayload(payload))).build()).awaitResult().token()
    }
}

class NativePasskeys(context: Context) {
    private val manager = CredentialManager.create(context)
    suspend fun register(activity: Activity, options: JSONObject): JSONObject {
        val result = manager.createCredential(activity, CreatePublicKeyCredentialRequest(options.toString())) as CreatePublicKeyCredentialResponse
        return JSONObject(result.registrationResponseJson)
    }
    suspend fun authenticate(activity: Activity, options: JSONObject): JSONObject {
        val result = manager.getCredential(activity, GetCredentialRequest(listOf(GetPublicKeyCredentialOption(options.toString()))))
        return JSONObject((result.credential as PublicKeyCredential).authenticationResponseJson)
    }
}
