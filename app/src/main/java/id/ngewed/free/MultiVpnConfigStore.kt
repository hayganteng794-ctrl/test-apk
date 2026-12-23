package id.ngewed.free

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyStore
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
        private const val LEGACY_IV_KEY = "iv"
        private const val LEGACY_DATA_KEY = "data"
        private const val MAX_PROFILES = 100
        private const val MAX_CONFIG_SIZE = 1024 * 1024
    }

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun getProfiles(): List<VpnProfile> {
        val current = prefs.getString(DATA_KEY, null)

        if (current != null) {
            require(current.isNotBlank()) {
                "Data VPN terenkripsi kosong. Data asli dipertahankan."
            }
            return parseProfiles(decryptCombined(current))
        }

        val legacyIv = prefs.getString(LEGACY_IV_KEY, null)
        val legacyData = prefs.getString(LEGACY_DATA_KEY, null)

        if (legacyIv == null && legacyData == null) {
            return emptyList()
        }

        require(!legacyIv.isNullOrBlank() && !legacyData.isNullOrBlank()) {
            "Data VPN lama tidak lengkap. Data asli dipertahankan."
        }

        val key = getExistingKey()
            ?: throw IllegalStateException(
                "Kunci enkripsi VPN lama tidak ditemukan. Data tidak diubah."
            )

        val iv = Base64.decode(legacyIv, Base64.NO_WRAP)

        require(iv.size == 12) {
            "IV VPN lama tidak valid. Data asli dipertahankan."
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            key,
            GCMParameterSpec(128, iv)
        )

        val plain = String(
            cipher.doFinal(
                Base64.decode(legacyData, Base64.NO_WRAP)
            ),
            StandardCharsets.UTF_8
        )

        val profiles = parseProfiles(plain)

        // Migrasi hanya setelah data lama berhasil dibaca.
        saveProfilesInternal(profiles)

        return profiles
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

        com.wireguard.config.Config.parse(config.byteInputStream())

        // Tidak akan menimpa data jika pembacaan data lama gagal.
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
        saveProfilesInternal(profiles)

        return profile
    }

    @Synchronized
    fun removeProfile(id: String): Boolean {
        val profiles = getProfiles().toMutableList()
        val removed = profiles.removeAll { it.id == id }

        if (removed) {
            saveProfilesInternal(profiles)
        }

        return removed
    }

    @Synchronized
    fun updateProfile(profile: VpnProfile): Boolean {
        val profiles = getProfiles().toMutableList()
        val index = profiles.indexOfFirst { it.id == profile.id }

        if (index == -1) return false

        profiles[index] = profile
        saveProfilesInternal(profiles)

        return true
    }

    private fun parseProfiles(json: String): List<VpnProfile> {
        val array = JSONArray(json)

        require(array.length() <= MAX_PROFILES) {
            "Jumlah profil VPN melebihi batas."
        }

        val profiles = mutableListOf<VpnProfile>()
        val ids = mutableSetOf<String>()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i)
                ?: throw IllegalStateException(
                    "Data profil VPN ${i + 1} tidak valid."
                )

            val id = item.optString("id", "").trim()
            val name = item.optString("name", "").trim()
            val config = item.optString("config", "")

            require(id.isNotBlank() && name.isNotBlank() && config.isNotBlank()) {
                "Data profil VPN ${i + 1} tidak lengkap."
            }

            require(config.toByteArray(StandardCharsets.UTF_8).size <= MAX_CONFIG_SIZE) {
                "Konfigurasi VPN ${i + 1} terlalu besar."
            }

            require(ids.add(id)) {
                "ID profil VPN duplikat."
            }

            profiles.add(
                VpnProfile(
                    id = id,
                    name = name,
                    config = config,
                    countryCode = item.optString("countryCode", "")
                        .takeIf { it.isNotBlank() },
                    countryName = item.optString("countryName", "")
                        .takeIf { it.isNotBlank() }
                )
            )
        }

        return profiles
    }

    @Synchronized
    private fun saveProfilesInternal(profiles: List<VpnProfile>) {
        require(profiles.size <= MAX_PROFILES) {
            "Maksimal $MAX_PROFILES profil VPN"
        }

        val array = JSONArray()

        profiles.forEach { profile ->
            array.put(
                JSONObject().apply {
                    put("id", profile.id)
                    put("name", profile.name)
                    put("config", profile.config)
                    put("countryCode", profile.countryCode ?: "")
                    put("countryName", profile.countryName ?: "")
                }
            )
        }

        val encrypted = encryptCombined(array.toString())

        val saved = prefs.edit()
            .putString(DATA_KEY, encrypted)
            .remove(LEGACY_IV_KEY)
            .remove(LEGACY_DATA_KEY)
            .commit()

        check(saved) {
            "Gagal menyimpan VPN. Data lama dipertahankan."
        }
    }

    private fun encryptCombined(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())

        val encrypted = cipher.doFinal(
            value.toByteArray(StandardCharsets.UTF_8)
        )

        return Base64.encodeToString(
            cipher.iv + encrypted,
            Base64.NO_WRAP
        )
    }

    private fun decryptCombined(value: String): String {
        val combined = Base64.decode(value, Base64.NO_WRAP)

        require(combined.size > 12) {
            "Data VPN terenkripsi tidak valid."
        }

        val iv = combined.copyOfRange(0, 12)
        val encrypted = combined.copyOfRange(12, combined.size)

        val key = getExistingKey()
            ?: throw IllegalStateException(
                "Kunci enkripsi VPN tidak ditemukan. Data tidak diubah."
            )

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        cipher.init(
            Cipher.DECRYPT_MODE,
            key,
            GCMParameterSpec(128, iv)
        )

        return String(
            cipher.doFinal(encrypted),
            StandardCharsets.UTF_8
        )
    }

    private fun getExistingKey(): SecretKey? {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)

        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateKey(): SecretKey {
        getExistingKey()?.let { return it }

        check(
            prefs.getString(DATA_KEY, null) == null &&
                prefs.getString(LEGACY_DATA_KEY, null) == null
        ) {
            "Data VPN terenkripsi ditemukan tetapi kuncinya tidak tersedia. Penyimpanan diblokir agar data tidak tertimpa."
        }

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
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )

        return generator.generateKey()
    }
}
