package `in`.namoid.android

import android.content.Context
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.math.BigInteger
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class NamoIdException(val code: String) : Exception(code)
class Interaction internal constructor(internal var value: JSONObject) {
    val id: String get() = value.getString("id")
    val version: Int get() = value.getInt("version")
    val status: String get() = value.getString("status")
    val allowedActions: List<String> get() = value.optJSONArray("allowed_actions")?.let { array -> (0 until array.length()).map(array::getString) } ?: emptyList()
    val presentation: JSONObject get() = value.optJSONObject("presentation") ?: JSONObject()
    val publicKeyOptions: JSONObject? get() = value.optJSONObject("public_key")
    val authenticatorUri: String? get() = value.optString("otpauth_uri").takeIf { it.isNotEmpty() }
    val recoveryCodes: List<String> get() = value.optJSONArray("recovery_codes")?.let { array -> (0 until array.length()).map(array::getString) } ?: emptyList()
    override fun toString() = "Interaction(id=$id,status=$status)"
}

class NamoId(context: Context, val issuer: URI, val clientId: String, private val apiOrigins: Set<String> = emptySet()) {
    private val keys = DeviceKeys(context.applicationContext, "$issuer|$clientId")
    private val mutex = Mutex()
    private val nonces = mutableMapOf<String, String>()
    init { require(issuer.scheme == "https" && issuer.host != null && issuer.rawQuery == null && issuer.fragment == null && issuer.path in listOf("", "/")) }
    val keyThumbprint get() = keys.thumbprint
    private fun endpoint(path: String) = issuer.resolve(path)
    private suspend fun call(method: String, uri: URI, body: String? = null, contentType: String = "application/json", authorization: String? = null, accessToken: String? = null, signed: Boolean = true): JSONObject = withContext(Dispatchers.IO) {
        repeat(2) { attempt ->
            val connection = uri.toURL().openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false; connection.connectTimeout = 10000; connection.readTimeout = 15000
                connection.requestMethod = method; connection.setRequestProperty("Accept", "application/json")
                authorization?.let { connection.setRequestProperty("Authorization", it) }
                val origin = "${uri.scheme}://${uri.rawAuthority}"
                if (signed) connection.setRequestProperty("DPoP", keys.proof(method, uri, nonces[origin], accessToken))
                body?.let { connection.doOutput = true; connection.setRequestProperty("Content-Type", contentType); connection.outputStream.use { stream -> stream.write(it.toByteArray()) } }
                val status = connection.responseCode
                val text = (if (status in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}"
                val result = if (text.isBlank()) JSONObject() else JSONObject(text)
                if (status == 401 && result.optString("error") == "use_dpop_nonce" && attempt == 0) {
                    nonces[origin] = connection.getHeaderField("DPoP-Nonce") ?: throw NamoIdException("missing_dpop_nonce")
                } else {
                    if (status !in 200..299) throw NamoIdException(result.optString("error", "request_failed"))
                    return@withContext result
                }
            } finally { connection.disconnect() }
        }
        throw NamoIdException("invalid_dpop_proof")
    }
    fun hasSession(): Boolean = keys.read().has("tokens")
    suspend fun cancel(interaction: Interaction) = mutex.withLock {
        try { call("DELETE", endpoint("/v1/auth/interactions/${interaction.id}"), authorization = "NamoID-Interaction ${interaction.value.getString("interaction_token")}") }
        finally { keys.write(keys.read().apply { remove("interaction"); remove("transaction") }) }
    }
    suspend fun configuration(): JSONObject = mutex.withLock {
        call("GET", endpoint("/v1/auth/config?client_id=" + java.net.URLEncoder.encode(clientId, "UTF-8")), signed = false)
    }
    suspend fun attestationChallenge(): String = mutex.withLock {
        call("POST", endpoint("/v1/auth/attestation/challenges"), JSONObject().put("client_id", clientId).put("key_thumbprint", keyThumbprint).toString(), signed = false).getString("challenge")
    }
    /** Hash this exact payload before obtaining Play Integrity. The SDK adds explicit nulls. */
    fun startPayload(mode: String, supportedActions: List<String>, challenge: String, targetClientId: String? = null, redirectUri: String? = null, scope: String = "openid profile phone offline_access", resource: String? = null): JSONObject {
        require(mode in listOf("native_code", "web_authorization"))
        val transaction = JSONObject().put("state", random()).put("nonce", random()).put("verifier", random()).put("resource", resource ?: JSONObject.NULL)
        keys.write(keys.read().put("transaction", transaction))
        return JSONObject().put("client_id", clientId).put("mode", mode).put("dpop_jkt", keyThumbprint).put("target_client_id", targetClientId ?: JSONObject.NULL).put("supported_actions", JSONArray(supportedActions)).put("scope", scope).put("resource", resource ?: JSONObject.NULL).put("redirect_uri", redirectUri ?: JSONObject.NULL).put("state", transaction.getString("state")).put("nonce", transaction.getString("nonce")).put("code_challenge", sha(transaction.getString("verifier"))).put("challenge", challenge)
    }
    suspend fun start(payload: JSONObject, integrityToken: String): Interaction = mutex.withLock {
        val request = JSONObject(payload.toString()).put("integrity_token", integrityToken)
        val response = call("POST", endpoint("/v1/auth/interactions"), request.toString())
        keys.write(keys.read().put("interaction", response))
        Interaction(response)
    }
    private fun update(interaction: Interaction, result: JSONObject): Interaction {
        val token = interaction.value.getString("interaction_token")
        interaction.value = result.put("interaction_token", token)
        keys.write(keys.read().put("interaction", interaction.value))
        return interaction
    }
    fun actionPayload(interaction: Interaction, action: String, input: JSONObject = JSONObject(), challenge: String? = null, idempotencyKey: String? = null): JSONObject = JSONObject().put("action", action).put("version", interaction.version).put("input", input).put("idempotency_key", idempotencyKey ?: JSONObject.NULL).put("challenge", challenge ?: JSONObject.NULL)
    suspend fun advance(interaction: Interaction, payload: JSONObject, integrityToken: String? = null): Interaction = mutex.withLock {
        val request = JSONObject(payload.toString()).put("integrity_token", integrityToken ?: JSONObject.NULL)
        update(interaction, call("POST", endpoint("/v1/auth/interactions/${interaction.id}/actions"), request.toString(), authorization = "NamoID-Interaction ${interaction.value.getString("interaction_token")}"))
    }
    suspend fun resume(): Interaction? = mutex.withLock {
        val saved = keys.read().optJSONObject("interaction") ?: return@withLock null
        val interaction = Interaction(saved)
        update(interaction, call("GET", endpoint("/v1/auth/interactions/${interaction.id}"), authorization = "NamoID-Interaction ${saved.getString("interaction_token")}"))
    }
    suspend fun bindWebRequest(interaction: Interaction, requestUri: String): Interaction = mutex.withLock {
        update(interaction, call("POST", endpoint("/v1/auth/interactions/${interaction.id}/bind-web-request"), JSONObject().put("version", interaction.version).put("request_uri", requestUri).toString(), authorization = "NamoID-Interaction ${interaction.value.getString("interaction_token")}"))
    }
    suspend fun complete(interaction: Interaction, redirectUri: String? = null): JSONObject = mutex.withLock {
        val result = call("POST", endpoint("/v1/auth/interactions/${interaction.id}/complete"), JSONObject().put("version", interaction.version).toString(), authorization = "NamoID-Interaction ${interaction.value.getString("interaction_token")}")
        if (result.has("code")) {
            val tx = keys.read().getJSONObject("transaction")
            if (result.getString("state") != tx.getString("state") || result.getString("issuer") != issuer.toString().trimEnd('/')) throw NamoIdException("invalid_callback")
            val tokens = call("POST", endpoint("/v1/oauth/token"), form(mapOf("grant_type" to "authorization_code", "client_id" to clientId, "code" to result.getString("code"), "redirect_uri" to (redirectUri ?: result.getString("redirect_uri")), "code_verifier" to tx.getString("verifier")).toMutableMap().apply { if (!tx.isNull("resource")) put("resource", tx.getString("resource")) }), "application/x-www-form-urlencoded")
            validateIdToken(tokens.getString("id_token"), tx.getString("nonce"))
            require(tokens.getString("token_type") == "DPoP")
            tokens.put("namoid_resource", tx.opt("resource") ?: JSONObject.NULL)
            tokens.put("expires_at", System.currentTimeMillis() + tokens.getLong("expires_in") * 1000)
            keys.write(JSONObject().put("tokens", tokens))
            JSONObject().put("status", "signed_in")
        } else {
            if (result.has("id")) update(interaction, result)
            else keys.write(keys.read().apply { remove("interaction"); remove("transaction") })
            result
        }
    }
    private suspend fun tokens(forceRefresh: Boolean = false): JSONObject {
        var tokens = keys.read().optJSONObject("tokens") ?: throw NamoIdException("signed_out")
        if (forceRefresh || tokens.getLong("expires_at") - System.currentTimeMillis() < 30000) {
            try {
                val next = call("POST", endpoint("/v1/oauth/token"), form(mapOf("grant_type" to "refresh_token", "client_id" to clientId, "refresh_token" to tokens.getString("refresh_token")).toMutableMap().apply { if (!tokens.isNull("namoid_resource")) put("resource", tokens.getString("namoid_resource")) }), "application/x-www-form-urlencoded")
                require(next.getString("token_type") == "DPoP")
                validateIdToken(next.getString("id_token"), null)
                next.put("namoid_resource", tokens.opt("namoid_resource") ?: JSONObject.NULL)
                next.put("expires_at", System.currentTimeMillis() + next.getLong("expires_in") * 1000)
                keys.write(keys.read().put("tokens", next)); tokens = next
            } catch (error: Exception) { keys.clear(); throw error }
        }
        return tokens
    }
    suspend fun refresh(): Unit = mutex.withLock { tokens(forceRefresh = true); Unit }
    suspend fun authenticatedRequest(uri: URI, method: String = "GET", body: JSONObject? = null): JSONObject = mutex.withLock {
        require(uri.scheme == "https" && "${uri.scheme}://${uri.rawAuthority}" in apiOrigins)
        val access = tokens().getString("access_token")
        call(method, uri, body?.toString(), authorization = "DPoP $access", accessToken = access)
    }
    suspend fun startWebTransfer(requestUri: String, supportedActions: List<String>): Interaction = mutex.withLock {
        val current = tokens()
        val result = call("POST", endpoint("/v1/auth/session-transfers"), JSONObject().put("client_id", clientId).put("refresh_token", current.getString("refresh_token")).put("request_uri", requestUri).put("supported_actions", JSONArray(supportedActions)).toString())
        keys.write(keys.read().put("interaction", result)); Interaction(result)
    }
    suspend fun logout() = mutex.withLock {
        val current = keys.read().optJSONObject("tokens")
        try { current?.optString("refresh_token")?.takeIf { it.isNotEmpty() }?.let { call("POST", endpoint("/v1/oauth/revoke"), form(mapOf("client_id" to clientId, "token" to it, "token_type_hint" to "refresh_token")), "application/x-www-form-urlencoded") } }
        finally { keys.clear() }
    }
    private suspend fun validateIdToken(encoded: String, nonce: String?) {
        val parts = encoded.split('.'); require(parts.size == 3)
        val decoder = Base64.getUrlDecoder()
        val header = JSONObject(String(decoder.decode(parts[0])))
        require(header.getString("alg") == "RS256")
        val discovery = call("GET", endpoint("/.well-known/openid-configuration"), signed = false)
        require(discovery.getString("issuer") == issuer.toString().trimEnd('/'))
        val jwksUri = URI(discovery.getString("jwks_uri")); require(jwksUri.scheme == issuer.scheme && jwksUri.authority == issuer.authority)
        val keys = call("GET", jwksUri, signed = false).getJSONArray("keys")
        val jwk = (0 until keys.length()).map { keys.getJSONObject(it) }.single { it.optString("kid") == header.optString("kid") && it.optString("kty") == "RSA" }
        val modulus = BigInteger(1, decoder.decode(jwk.getString("n"))); require(modulus.bitLength() in 2048..8192)
        val public = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(modulus, BigInteger(1, decoder.decode(jwk.getString("e")))))
        require(Signature.getInstance("SHA256withRSA").run { initVerify(public); update("${parts[0]}.${parts[1]}".toByteArray()); verify(decoder.decode(parts[2])) })
        val claims = JSONObject(String(decoder.decode(parts[1])))
        val now = System.currentTimeMillis() / 1000
        val audiences = claims.optJSONArray("aud")?.let { array -> (0 until array.length()).map(array::getString) } ?: listOf(claims.getString("aud"))
        require(claims.getString("iss") == issuer.toString().trimEnd('/') && clientId in audiences && claims.getLong("exp") > now && claims.getLong("iat") <= now + 5 && claims.optLong("nbf", 0) <= now + 5 && claims.getString("sub").isNotEmpty())
        if (audiences.size > 1 || claims.has("azp")) require(claims.optString("azp") == clientId)
        if (nonce != null) require(claims.getString("nonce") == nonce)
    }
    private fun form(values: Map<String, String>): String = values.entries.joinToString("&") { "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}" }
}
