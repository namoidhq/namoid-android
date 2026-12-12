package `in`.namoid.android

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.browser.customtabs.CustomTabsCallback
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsService
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.browser.customtabs.CustomTabsSession
import androidx.browser.trusted.TrustedWebActivityIntentBuilder
import org.json.JSONObject

/** Owns exactly one launch/session. Do not reuse it after navigation or activity disposal. */
class TwaHandoff(private val context: Context, private val origin: Uri, private val bootstrap: Uri, private val onRequest: (String) -> Unit, private val onFailure: (String) -> Unit) : AutoCloseable {
    private val launchId = random()
    private var session: CustomTabsSession? = null
    private var validated = false
    private var ready = false
    private var pendingRequest: String? = null
    private var bound = false
    private var launched = false
    private var consumed = false
    init {
        require(origin.scheme == "https" && origin.path.isNullOrEmpty() && origin.query == null && origin.fragment == null)
        require(bootstrap.scheme == origin.scheme && bootstrap.authority == origin.authority)
    }
    private val callback = object : CustomTabsCallback() {
        override fun onRelationshipValidationResult(relation: Int, requestedOrigin: Uri, result: Boolean, extras: Bundle?) {
            if (relation != CustomTabsService.RELATION_USE_AS_ORIGIN || requestedOrigin != origin) return
            validated = result
            if (!result) { onFailure("origin_validation_failed"); close(); return }
            val uri = bootstrap.buildUpon().appendQueryParameter("launchId", launchId).build()
            TrustedWebActivityIntentBuilder(uri).build(requireNotNull(session)).launchTrustedWebActivity(context)
        }
        override fun onNavigationEvent(event: Int, extras: Bundle?) {
            if (event == NAVIGATION_STARTED && (consumed || pendingRequest != null)) { close(); return }
            if (event == NAVIGATION_STARTED) { ready = false }
            if (event == NAVIGATION_FINISHED && validated) {
                if (session?.requestPostMessageChannel(origin, origin, Bundle()) != true) onFailure("channel_unavailable")
            }
        }
        override fun onMessageChannelReady(extras: Bundle?) {
            if (!validated) return
            ready = true
            session?.postMessage(JSONObject().put("type", "namoid.connect").put("launchId", launchId).toString(), null)
        }
        override fun onPostMessage(message: String, extras: Bundle?) {
            if (!ready || !validated || pendingRequest != null || message.length > 2048) return
            val value = runCatching { JSONObject(message) }.getOrNull() ?: return
            if (value.optString("type") != "namoid.authorization_request" || value.optString("launchId") != launchId) return
            val reference = value.optString("requestUri")
            if (!reference.startsWith("urn:ietf:params:oauth:request_uri:") || reference.length > 512) return
            pendingRequest = reference
            onRequest(reference)
        }
    }
    private val connection = object : CustomTabsServiceConnection() {
        override fun onCustomTabsServiceConnected(name: ComponentName, client: CustomTabsClient) {
            if (name.packageName != "com.android.chrome") { onFailure("unsupported_browser"); close(); return }
            client.warmup(0)
            session = client.newSession(callback)
            if (session?.validateRelationship(CustomTabsService.RELATION_USE_AS_ORIGIN, origin, null) != true) onFailure("origin_validation_failed")
        }
        override fun onServiceDisconnected(name: ComponentName) { ready = false; validated = false; session = null; onFailure("browser_disconnected") }
    }
    fun launch() {
        check(!launched)
        launched = true
        bound = CustomTabsClient.bindCustomTabsService(context, "com.android.chrome", connection)
        if (!bound) onFailure("unsupported_browser")
    }
    fun authorizationReady(requestUri: String) {
        check(ready && validated && pendingRequest == requestUri)
        val result = session?.postMessage(JSONObject().put("type", "namoid.authorization_ready").put("launchId", launchId).put("requestUri", requestUri).toString(), null)
        if (result != CustomTabsService.RESULT_SUCCESS) onFailure("channel_unavailable")
        consumed = true
        ready = false
    }
    override fun close() {
        ready = false; validated = false; pendingRequest = null; session = null
        if (bound) { bound = false; context.unbindService(connection) }
    }
}
