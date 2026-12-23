package id.ngewed.free

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.wireguard.config.Config
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class VpnProfile(
    val id: String,
    val name: String,
    val config: String
)

class MultiVpnConfigStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "ngewed_multi_vpn_store",
        Context.MODE_PRIVATE
    )

    private val alias = "ngewed_multi_vpn_key"

    companion object {
        private const val MAX_PROFILES = 100
        private const val MAX_NAME_LENGTH = 60
        private const val MAX_CONFIG_SIZE = 1024 * 1024

        private const val KEY_IV = "iv"
        private const val KEY_DATA = "data"
    }

    @Synchronized
    fun getProfiles(): List<VpnProfile> {
        val ivText = prefs.getString(KEY_IV, null)
        val dataText = prefs.getString(KEY_DATA, null)

        if (ivText == null && dataText == null) {
            return emptyList()
        }

        require(!ivText.isNullOrBlank() && !dataText.isNullOrBlank()) {
            "Data profil VPN tidak lengkap."
        }

        val key = getExistingKey()
            ?: throw IllegalStateException(
                "Kunci keamanan VPN tidak ditemukan. Data terenkripsi tidak dapat dibuka."
            )

        val iv = Base64.decode(ivText, Base64.NO_WRAP)
        val encryptedData = Base64.decode(dataText, Base64.NO_WRAP)

        require(iv.size == 12) {
            "Data IV VPN tidak valid."
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        cipher.init(
            Cipher.DECRYPT_MODE,
            key,
            GCMParameterSpec(128, iv)
        )

        val plainBytes = cipher.doFinal(encryptedData)
        val plainText = plainBytes.toString(Charsets.UTF_8)

        val array = JSONArray(plainText)

        require(array.length() <= MAX_PROFILES) {
            "Jumlah profil VPN melebihi batas."
        }

        val result = ArrayList<VpnProfile>()

        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)

            val profile = VpnProfile(
                id = item.getString("id"),
                name = item.getString("name"),
                config = item.getString("config")
            )

            validateProfile(profile)

            result.add(profile)
        }

        return result
    }

    @Synchronized
    fun addProfile(
        name: String,
        config: String
    ): VpnProfile {

        val cleanName = name.trim()

        require(cleanName.isNotEmpty()) {
            "Nama server tidak boleh kosong."
        }

        require(cleanName.length <= MAX_NAME_LENGTH) {
            "Nama server maksimal $MAX_NAME_LENGTH karakter."
        }

        validateConfig(config)

        val profiles = getProfiles().toMutableList()

        require(profiles.size < MAX_PROFILES) {
            "Maksimal $MAX_PROFILES profil VPN."
        }

        val profile = VpnProfile(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            config = config.trim()
        )

        profiles.add(profile)

        saveProfiles(profiles)

        return profile
    }

    @Synchronized
    fun removeProfile(id: String) {
        require(id.isNotBlank()) {
            "ID profil tidak valid."
        }

        val profiles = getProfiles()
            .filterNot { it.id == id }

        saveProfiles(profiles)
    }

    @Synchronized
    fun saveProfiles(profiles: List<VpnProfile>) {

        require(profiles.size <= MAX_PROFILES) {
            "Maksimal $MAX_PROFILES profil VPN."
        }

        profiles.forEach {
            validateProfile(it)
        }

        val ids = profiles.map { it.id }.toSet()

        require(ids.size == profiles.size) {
            "Ditemukan ID profil VPN duplikat."
        }

        val array = JSONArray()

        profiles.forEach { profile ->
            array.put(
                JSONObject().apply {
                    put("id", profile.id)
                    put("name", profile.name)
                    put("config", profile.config)
                }
            )
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        cipher.init(
            Cipher.ENCRYPT_MODE,
            getOrCreateKey()
        )

        val encryptedData = cipher.doFinal(
            array.toString().toByteArray(Charsets.UTF_8)
        )

        val ivText = Base64.encodeToString(
            cipher.iv,
            Base64.NO_WRAP
        )

        val dataText = Base64.encodeToString(
            encryptedData,
            Base64.NO_WRAP
        )

        val saved = prefs.edit()
            .putString(KEY_IV, ivText)
            .putString(KEY_DATA, dataText)
            .commit()

        check(saved) {
            "Gagal menyimpan profil VPN."
        }
    }

    private fun validateProfile(profile: VpnProfile) {
        require(profile.id.isNotBlank()) {
            "ID profil VPN kosong."
        }

        require(profile.name.isNotBlank()) {
            "Nama profil VPN kosong."
        }

        require(profile.name.length <= MAX_NAME_LENGTH) {
            "Nama profil VPN terlalu panjang."
        }

        validateConfig(profile.config)
    }

    private fun validateConfig(config: String) {
        require(config.isNotBlank()) {
            "Konfigurasi WireGuard kosong."
        }

        require(config.toByteArray(Charsets.UTF_8).size <= MAX_CONFIG_SIZE) {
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
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
        }

        return keyStore.getKey(alias, null) as? SecretKey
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
