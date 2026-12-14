package com.eoinknd16.nexus.update

import android.util.Base64
import com.google.crypto.tink.subtle.Ed25519Verify
import org.json.JSONObject
import java.io.File
import java.security.GeneralSecurityException
import java.security.MessageDigest

/**
 * Checks that an update is genuinely ours before Nexus uses it.
 *
 * Every release is signed when it's published (.github/scripts/sign-release.mjs): a small manifest
 * lists the product, version and the SHA-512 of each file, signed with Nexus's Ed25519 release key,
 * which lives only in the repos' GitHub secrets. The app checks the signature against the public
 * keys below, then checks each downloaded file against the manifest before installing or using it.
 */
object ReleaseSignature {
    /** Public halves of the release keys. "c5084dda" signs every release; "74ae584c" is the offline backup. */
    private val KEYS = mapOf(
        "c5084dda" to "lULNbX3JVlGiU7CyMBwoPcwyW6RmJL14lz1W0cSlGb0=",
        "74ae584c" to "HWYdaeXqh4hOBJXALpxYdly5WdJuj9bgimCx4qwnXkg=",
    )

    /** File name of the signed manifest attached to each GitHub release. */
    const val ASSET = "nexus-release.sig.json"

    class Manifest(
        val product: String,
        val version: String,
        val channel: String?,
        val commit: String?,
        /** File name -> SHA-512 (hex). */
        val files: Map<String, String>,
    )

    class Invalid(message: String) : SecurityException(message)

    /** Checks a signed manifest ({signed, signature, key}) and returns what it lists, or throws [Invalid]. */
    fun open(envelope: String): Manifest {
        val env = runCatching { JSONObject(envelope) }.getOrNull() ?: throw Invalid("Update isn't signed")
        val key = KEYS[env.optString("key")] ?: throw Invalid("Update isn't signed")
        val signed = env.optString("signed").takeIf { it.isNotEmpty() } ?: throw Invalid("Update isn't signed")
        val signature = runCatching { Base64.decode(env.optString("signature"), Base64.DEFAULT) }.getOrNull()
            ?: throw Invalid("Update isn't signed")
        try {
            Ed25519Verify(Base64.decode(key, Base64.DEFAULT)).verify(signature, signed.toByteArray(Charsets.UTF_8))
        } catch (e: GeneralSecurityException) {
            throw Invalid("Update signature doesn't match")
        }
        val m = JSONObject(signed)
        val files = m.optJSONObject("files") ?: throw Invalid("Update isn't signed")
        return Manifest(
            product = m.getString("product"),
            version = m.getString("version"),
            channel = m.optString("channel").takeIf { it.isNotEmpty() },
            commit = m.optString("commit").takeIf { it.isNotEmpty() },
            files = files.keys().asSequence().associateWith { files.getString(it).lowercase() },
        )
    }

    fun sha512(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-512").digest(bytes))

    fun sha512(file: File): String {
        val md = MessageDigest.getInstance("SHA-512")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return hex(md.digest())
    }

    private fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }
}
