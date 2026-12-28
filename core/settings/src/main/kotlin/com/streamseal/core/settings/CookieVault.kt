package com.streamseal.core.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.streamseal.core.database.CookieSiteDao
import com.streamseal.core.database.toEntity
import com.streamseal.core.database.toModel
import com.streamseal.core.model.CookieSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts user-imported Netscape cookies.txt files locally using Android Keystore AES-256-GCM.
 * Never reads cookies from other apps and never logs raw cookie content.
 */
class CookieVault(
    private val context: Context,
    private val cookieSiteDao: CookieSiteDao
) {
    private val keyAlias = "streamseal_cookie_aes_key_v1"
    private val vaultDir = File(context.noBackupFilesDir, "cookie_vault").apply { mkdirs() }
    private val tempRuntimeDir = File(context.cacheDir, "cookie_runtime").apply { mkdirs() }

    fun observeSites(): Flow<List<CookieSite>> =
        cookieSiteDao.observeAll().map { list -> list.map { it.toModel() } }

    suspend fun importNetscapeCookies(rawContent: String, displayNameHint: String? = null): Result<List<CookieSite>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val lines = rawContent.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toList()

                val grouped = mutableMapOf<String, MutableList<String>>()
                val minExpiry = mutableMapOf<String, Long>()

                for (line in lines) {
                    if (line.startsWith("#") && !line.startsWith("#HttpOnly_")) continue
                    val normalized = line.removePrefix("#HttpOnly_")
                    val cols = normalized.split('\t')
                    if (cols.size < 7) continue
                    val domain = cols[0].trimStart('.').lowercase()
                    if (domain.isBlank()) continue
                    val rootDomain = extractSiteKey(domain)
                    grouped.getOrPut(rootDomain) { mutableListOf() }.add(line)

                    val expiry = cols[4].toLongOrNull()
                    if (expiry != null && expiry > 0L) {
                        val existing = minExpiry[rootDomain]
                        if (existing == null || expiry < existing) {
                            minExpiry[rootDomain] = expiry
                        }
                    }
                }

                if (grouped.isEmpty()) {
                    throw IllegalArgumentException("未在文件中检测到有效的 Netscape 格式 Cookie 记录。")
                }

                val saved = mutableListOf<CookieSite>()
                val now = System.currentTimeMillis()
                for ((domain, domainLines) in grouped) {
                    val id = domain.replace(Regex("[^a-z0-9._-]"), "_")
                    val content = buildString {
                        appendLine("# Netscape HTTP Cookie File")
                        appendLine("# Managed locally by StreamSeal (encrypted at rest)")
                        domainLines.forEach { appendLine(it) }
                    }
                    val encrypted = encrypt(content.toByteArray(Charsets.UTF_8))
                    File(vaultDir, "$id.enc").writeBytes(encrypted)

                    val site = CookieSite(
                        id = id,
                        domain = domain,
                        displayName = displayNameHint?.takeIf { grouped.size == 1 } ?: domain,
                        entryCount = domainLines.size,
                        expiresAtEpochSec = minExpiry[domain],
                        updatedAtMillis = now
                    )
                    cookieSiteDao.upsert(site.toEntity())
                    saved.add(site)
                }
                saved
            }
        }

    /**
     * Decrypts matching domain cookie to a short-lived private cache file for yt-dlp execution.
     * Caller MUST invoke [deleteTempCookieFile] in a finally block.
     */
    suspend fun materializeCookieFileForUrl(url: String): File? = withContext(Dispatchers.IO) {
        val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return@withContext null
        val sites = cookieSiteDao.getAll()
        val matching = sites.filter { entity ->
            host == entity.domain || host.endsWith(".${entity.domain}")
        }
        if (matching.isEmpty()) return@withContext null

        val mergedLines = mutableListOf("# Netscape HTTP Cookie File")
        for (site in matching) {
            val encFile = File(vaultDir, "${site.id}.enc")
            if (!encFile.exists()) continue
            runCatching {
                val plain = String(decrypt(encFile.readBytes()), Charsets.UTF_8)
                plain.lineSequence()
                    .filter { it.isNotBlank() && !it.startsWith("# Netscape") && !it.startsWith("# Managed") }
                    .forEach { mergedLines.add(it) }
            }
        }
        if (mergedLines.size <= 1) return@withContext null

        val tempFile = File(tempRuntimeDir, "ck_${UUID.randomUUID()}.txt")
        tempFile.writeText(mergedLines.joinToString("\n"), Charsets.UTF_8)
        tempFile
    }

    fun deleteTempCookieFile(file: File?) {
        if (file != null && file.exists()) {
            // Overwrite before deleting to minimize residue
            runCatching {
                val len = file.length().toInt().coerceAtMost(65536)
                if (len > 0) file.writeBytes(ByteArray(len))
                file.delete()
            }
        }
    }

    suspend fun deleteSite(id: String) = withContext(Dispatchers.IO) {
        File(vaultDir, "$id.enc").delete()
        cookieSiteDao.deleteById(id)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        vaultDir.listFiles()?.forEach { it.delete() }
        tempRuntimeDir.listFiles()?.forEach { it.delete() }
        cookieSiteDao.clearAll()
    }

    private fun extractSiteKey(domain: String): String {
        val parts = domain.split('.')
        return if (parts.size >= 2) {
            parts.takeLast(2).joinToString(".")
        } else {
            domain
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainBytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainBytes)
        return byteArrayOf(iv.size.toByte()) + iv + cipherText
    }

    private fun decrypt(payload: ByteArray): ByteArray {
        val ivLen = payload[0].toInt() and 0xFF
        val iv = payload.copyOfRange(1, 1 + ivLen)
        val cipherText = payload.copyOfRange(1 + ivLen, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }
}
