package id.ngewed.free

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.wireguard.config.Config
import java.io.ByteArrayInputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureConfigStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "wg_secure_store",
        Context.MODE_PRIVATE
    )

    private val alias = "ngewed_wireguard_config_key"

    companion object {
        private const val KEY_IV = "iv"
        private const val KEY_DATA = "data"
        private const val KEY_NAME = "name"
        private const val MAX_CONFIG_SIZE = 1024 * 1024
    }

    @Synchronized
    fun save(
        config: String,
        displayName: String
    ) {
        validateConfig(config)

        require(displayName.isNotBlank()) {
            "Nama konfigurasi tidak boleh kosong."
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        cipher.init(
            Cipher.ENCRYPT_MODE,
            getOrCreateKey()
        )

        val encrypted = cipher.doFinal(
            config.toByteArray(Charsets.UTF_8)
        )

        val saved = prefs.edit()
            .putString(
                KEY_IV,
                Base64.encodeToString(
                    cipher.iv,
                    Base64.NO_WRAP
                )
            )
            .putString(
                KEY_DATA,
                Base64.encodeToString(
                    encrypted,
                    Base64.NO_WRAP
                )
            )
            .putString(KEY_NAME, displayName.trim())
            .commit()

        check(saved) {
            "Gagal menyimpan konfigurasi VPN lama."
        }
    }

    @Synchronized
    fun load(): Pair<String, String>? {
        val ivText = prefs.getString(KEY_IV, null)
        val dataText = prefs.getString(KEY_DATA, null)

        if (ivText == null && dataText == null) {
            return null
        }

        require(!ivText.isNullOrBlank() && !dataText.isNullOrBlank()) {
            "Data konfigurasi VPN lama tidak lengkap."
        }

        val key = getExistingKey()
            ?: throw IllegalStateException(
                "Kunci keamanan konfigurasi lama tidak ditemukan."
            )

        val iv = Base64.decode(
            ivText,
            Base64.NO_WRAP
        )

        require(iv.size == 12) {
            "IV konfigurasi VPN tidak valid."
        }

        val encrypted = Base64.decode(
            dataText,
            Base64.NO_WRAP
        )

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        cipher.init(
            Cipher.DECRYPT_MODE,
            key,
            GCMParameterSpec(128, iv)
        )

        val plain = cipher.doFinal(encrypted)
            .toString(Charsets.UTF_8)

        validateConfig(plain)

        val name = prefs.getString(
            KEY_NAME,
            "WireGuard.conf"
        ) ?: "WireGuard.conf"

        return plain to name
    }

    private fun validateConfig(config: String) {
        require(config.isNotBlank()) {
            "Konfigurasi WireGuard kosong."
        }

        require(
            config.toByteArray(Charsets.UTF_8).size <= MAX_CONFIG_SIZE
        ) {
            "Ukuran konfigurasi VPN terlalu besar."
        }

        try {
            Config.parse(
                ByteArrayInputStream(
                    config.toByteArray(Charsets.UTF_8)
                )
            )
        } catch (e: Exception) {
            throw IllegalArgumentException(
                "Konfigurasi WireGuard tidak valid: ${e.message}",
                e
            )
        }
    }

    private fun getExistingKey(): SecretKey? {
        val store = KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
        }

        return store.getKey(
            alias,
            null
        ) as? SecretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let {
            return it
        }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )

        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                    KeyProperties.ENCRYPTION_PADDING_NONE
                )
                .setRandomizedEncryptionRequired(true)
                .build()
        )

        return generator.generateKey()
    }
}
