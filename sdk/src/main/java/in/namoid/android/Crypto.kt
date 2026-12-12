package `in`.namoid.android

import android.content.Context
import android.util.AtomicFile
import java.io.File
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.net.URI
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

internal fun b64(value: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(value)
internal fun sha(value: String): String = b64(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))
internal fun random(): String = b64(ByteArray(32).also { SecureRandom().nextBytes(it) })
internal fun canonical(uri: URI): String {
    val host = if (uri.host.contains(":")) "[${uri.host.lowercase()}]" else uri.host.lowercase()
    val authority = host + if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
    return "${uri.scheme.lowercase()}://$authority${uri.rawPath.ifEmpty { "/" }}"
}

internal class DeviceKeys(context: Context, private val identity: String) {
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private val alias = "namoid.proof.${sha(identity)}"
    private val storageAlias = "namoid.storage.${sha(identity)}"
    private val vault = AtomicFile(File(context.noBackupFilesDir, "namoid.${sha(identity)}.vault"))
    init {
        if (vault.baseFile.exists() && (!store.containsAlias(alias) || !store.containsAlias(storageAlias))) vault.delete()
        if (!store.containsAlias(alias)) KeyPairGenerator.getInstance("EC", "AndroidKeyStore").apply {
            initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY).setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_SHA256).build())
        }.generateKeyPair()
        if (!store.containsAlias(storageAlias)) KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(storageAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun coordinate(value: BigInteger): String = b64(value.toByteArray().takeLast(32).toByteArray().let { ByteArray(32 - it.size) + it })
    private fun publicJwk(): JSONObject {
        val key = store.getCertificate(alias).publicKey as ECPublicKey
        return JSONObject().put("crv", "P-256").put("kty", "EC").put("x", coordinate(key.w.affineX)).put("y", coordinate(key.w.affineY))
    }
    val thumbprint: String get() {
        val key = publicJwk()
        return sha("{\"crv\":\"P-256\",\"kty\":\"EC\",\"x\":\"${key.getString("x")}\",\"y\":\"${key.getString("y")}\"}")
    }
    fun proof(method: String, uri: URI, nonce: String?, accessToken: String? = null): String {
        val header = JSONObject().put("typ", "dpop+jwt").put("alg", "ES256").put("jwk", publicJwk())
        val body = JSONObject().put("jti", UUID.randomUUID().toString()).put("iat", System.currentTimeMillis() / 1000).put("htm", method).put("htu", canonical(uri))
        nonce?.let { body.put("nonce", it) }; accessToken?.let { body.put("ath", sha(it)) }
        val encoded = b64(header.toString().toByteArray()) + "." + b64(body.toString().toByteArray())
        val der = Signature.getInstance("SHA256withECDSA").run { initSign(store.getKey(alias, null) as java.security.PrivateKey); update(encoded.toByteArray()); sign() }
        require(der[0].toInt() == 0x30 && der[2].toInt() == 2)
        val rLength = der[3].toInt() and 255
        val sIndex = 4 + rLength
        require(der[sIndex].toInt() == 2)
        val sLength = der[sIndex + 1].toInt() and 255
        fun fixed(value: ByteArray) = value.dropWhile { it == 0.toByte() }.toByteArray().let { require(it.size <= 32); ByteArray(32 - it.size) + it }
        return encoded + "." + b64(fixed(der.copyOfRange(4, sIndex)) + fixed(der.copyOfRange(sIndex + 2, sIndex + 2 + sLength)))
    }
    fun read(): JSONObject {
        if (!vault.baseFile.exists()) return JSONObject()
        val value = String(vault.readFully())
        val sealed = JSONObject(value)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, store.getKey(storageAlias, null) as SecretKey, GCMParameterSpec(128, Base64.getDecoder().decode(sealed.getString("iv"))))
        cipher.updateAAD(identity.toByteArray())
        return JSONObject(String(cipher.doFinal(Base64.getDecoder().decode(sealed.getString("data")))))
    }
    fun write(value: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, store.getKey(storageAlias, null) as SecretKey)
        cipher.updateAAD(identity.toByteArray())
        val encoded = JSONObject().put("iv", Base64.getEncoder().encodeToString(cipher.iv)).put("data", Base64.getEncoder().encodeToString(cipher.doFinal(value.toString().toByteArray())))
        val stream = vault.startWrite()
        try { stream.write(encoded.toString().toByteArray()); vault.finishWrite(stream) }
        catch (failure: Exception) { vault.failWrite(stream); throw failure }
    }
    fun clear() { vault.delete() }
}
