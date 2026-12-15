// upbox: Nextcloud app password storage encrypted with an Android Keystore AES-GCM key.
// The encrypted cube lives in a separate private preferences file that is not part of
// Lawnchair backups, Android full backups or any JSON export.
package app.upbox.search

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.upbox.search.model.NextcloudCredentials
import app.upbox.search.model.NextcloudUrls
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

object NextcloudCredentialStore {
    private const val PREFS_NAME = "upbox_search_nextcloud_credentials"
    private const val KEY_ALIAS = "upbox_search_nextcloud_v1"
    private const val KEY_IV = "iv"
    private const val KEY_CIPHERTEXT = "ciphertext"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    @JvmStatic
    fun load(context: Context): NextcloudCredentials? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ivText = prefs.getString(KEY_IV, null) ?: return null
        val cipherText = prefs.getString(KEY_CIPHERTEXT, null) ?: return null
        return try {
            val key = existingKey() ?: return null
            val iv = Base64.decode(ivText, Base64.NO_WRAP)
            val encrypted = Base64.decode(cipherText, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val json = JSONObject(cipher.doFinal(encrypted).toString(Charsets.UTF_8))
            val server = NextcloudUrls.normalizeServer(json.optString("server")) ?: return null
            val loginName = json.optString("loginName").trim()
            val appPassword = json.optString("appPassword")
            if (loginName.isEmpty() || appPassword.isEmpty()) return null
            NextcloudCredentials(server, loginName, appPassword)
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic
    fun save(context: Context, credentials: NextcloudCredentials) {
        val server = NextcloudUrls.normalizeServer(credentials.server)
            ?: throw IllegalArgumentException("Invalid server URL")
        val payload = JSONObject()
            .put("server", server)
            .put("loginName", credentials.loginName)
            .put("appPassword", credentials.appPassword)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(payload)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(KEY_CIPHERTEXT, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .commit()
    }

    @JvmStatic
    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @JvmStatic
    fun isConfigured(context: Context): Boolean = load(context) != null

    private fun existingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) return null
        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateKey(): SecretKey {
        existingKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}
