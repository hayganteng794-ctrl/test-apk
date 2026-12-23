
package id.ngewed.free

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class VpnProfile(
    val id: String,
    val name: String,
    val config: String,
    val countryCode: String? = null,
    val countryName: String? = null
)

class MultiVpnConfigStore(context: Context) {

    companion object {
        private const val PREFS_NAME = "ngewed_multi_vpn_store"
        private const val KEY_ALIAS = "ngewed_multi_vpn_key"
        private const val DATA_KEY = "encrypted_profiles"
        private const val MAX_PROFILES = 100
        private const val MAX_CONFIG_SIZE = 1024 * 1024
    }

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getProfiles(): List<VpnProfile> {
        return try {
            val encrypted = prefs.getString(DATA_KEY, null)
                ?: return emptyList()

            val json = decrypt(encrypted)
            val array = JSONArray(json)
            val profiles = mutableListOf<VpnProfile>()

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue

                val id = item.optString("id", "")
                val name = item.optString("name", "")
                val config = item.optString("config", "")

                if (id.isBlank() || name.isBlank() || config.isBlank()) {
                    continue
                }

                val countryCode = item.optString("countryCode", "")
                    .takeIf { it.isNotBlank() }

                val countryName = item.optString("countryName", "")
                    .takeIf { it.isNotBlank() }

                profiles.add(
                    VpnProfile(
                        id = id,
                        name = name,
                        config = config,
                        countryCode = countryCode,
                        countryName = countryName
                    )
                )
            }

            profiles
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun addProfile(
        name: String,
        config: String,
        countryCode: String? = null,
        countryName: String? = null
    ): VpnProfile {
        val cleanName = name.trim()

        require(cleanName.isNotBlank()) {
            "Nama VPN tidak boleh kosong"
        }

        require(config.isNotBlank()) {
            "Konfigurasi VPN kosong"
        }

        require(config.toByteArray(StandardCharsets.UTF_8).size <= MAX_CONFIG_SIZE) {
            "Konfigurasi VPN terlalu besar"
        }

        com.wireguard.config.Config.parse(
            config.byteInputStream()
        )

        val profiles = getProfiles().toMutableList()

        require(profiles.size < MAX_PROFILES) {
            "Maksimal $MAX_PROFILES profil VPN"
        }

        val profile = VpnProfile(
            id = java.util.UUID.randomUUID().toString(),
            name = cleanName,
            config = config,
            countryCode = countryCode,
            countryName = countryName
        )

        profiles.add(profile)
        saveProfiles(profiles)

        return profile
    }

    @Synchronized
    fun removeProfile(id: String): Boolean {
        val profiles = getProfiles().toMutableList()
        val removed = profiles.removeAll { it.id == id }

        if (removed) {
            saveProfiles(profiles)
        }

        return removed
    }

    @Synchronized
    fun updateProfile(profile: VpnProfile): Boolean {
        val profiles = getProfiles().toMutableList()
        val index = profiles.indexOfFirst { it.id == profile.id }

        if (index == -1) return false

        profiles[index] = profile
        saveProfiles(profiles)

        return true
    }

    @Synchronized
    private fun saveProfiles(profiles: List<VpnProfile>) {
        val array = JSONArray()

        profiles.forEach { profile ->
            val item = JSONObject()
            item.put("id", profile.id)
            item.put("name", profile.name)
            item.put("config", profile.config)
            item.put("countryCode", profile.countryCode ?: "")
            item.put("countryName", profile.countryName ?: "")
            array.put(item)
        }

        val encrypted = encrypt(array.toString())

        check(
            prefs.edit()
                .putString(DATA_KEY, encrypted)
                .commit()
        ) {
            "Gagal menyimpan profil VPN"
        }
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())

        val encrypted = cipher.doFinal(
            value.toByteArray(StandardCharsets.UTF_8)
        )

        val combined = cipher.iv + encrypted

        return Base64.encodeToString(
            combined,
            Base64.NO_WRAP
        )
    }

    private fun decrypt(value: String): String {
        val combined = Base64.decode(value, Base64.NO_WRAP)

        require(combined.size > 12) {
            "Data VPN tidak valid"
        }

        val iv = combined.copyOfRange(0, 12)
        val encrypted = combined.copyOfRange(12, combined.size)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            getSecretKey(),
            GCMParameterSpec(128, iv)
        )

        return String(
            cipher.doFinal(encrypted),
            StandardCharsets.UTF_8
        )
    }

    private fun getSecretKey(): SecretKey {
        val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)

        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )

        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )

        return generator.generateKey()
    }
}
