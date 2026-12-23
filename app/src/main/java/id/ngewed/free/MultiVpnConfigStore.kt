
package id.ngewed.free

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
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

    private val prefs = context.getSharedPreferences(
        "ngewed_multi_vpn_store",
        Context.MODE_PRIVATE
    )

    private val alias = "ngewed_multi_vpn_key"

    fun getProfiles(): List<VpnProfile> {
        val ivText = prefs.getString("iv", null) ?: return emptyList()
        val dataText = prefs.getString("data", null) ?: return emptyList()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")

        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(
                128,
                Base64.decode(ivText, Base64.NO_WRAP)
            )
        )

        val plainText = cipher.doFinal(
            Base64.decode(dataText, Base64.NO_WRAP)
        ).toString(Charsets.UTF_8)

        val array = JSONArray(plainText)

        return buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)

                add(
                    VpnProfile(
                        id = item.getString("id"),
                        name = item.getString("name"),
                        config = item.getString("config")
                    )
                )
            }
        }
    }

    fun addProfile(name: String, config: String): VpnProfile {
        require(name.isNotBlank()) {
            "Nama server tidak boleh kosong."
        }

        require(config.contains("[Interface]") &&
                config.contains("[Peer]")) {
            "Konfigurasi WireGuard tidak valid."
        }

        val profiles = getProfiles().toMutableList()

        val profile = VpnProfile(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            config = config
        )

        profiles.add(profile)
        saveProfiles(profiles)

        return profile
    }

    fun removeProfile(id: String) {
        val profiles = getProfiles()
            .filterNot { it.id == id }

        saveProfiles(profiles)
    }

    fun saveProfiles(profiles: List<VpnProfile>) {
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

        val encrypted = cipher.doFinal(
            array.toString().toByteArray(Charsets.UTF_8)
        )

        prefs.edit()
            .putString(
                "iv",
                Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            )
            .putString(
                "data",
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            )
            .apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
        }

        (keyStore.getKey(alias, null) as? SecretKey)?.let {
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
