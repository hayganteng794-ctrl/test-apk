package id.ngewed.free

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class VpnConnectionHistory(
    val profileId: String,
    val profileName: String,
    val connectedAt: Long,
    val disconnectedAt: Long,
    val successful: Boolean
)

class VpnManagerStore(context: Context) {

    companion object {
        private const val PREFS_NAME = "ngewed_vpn_manager"
        private const val KEY_FAVORITES = "favorite_profiles"
        private const val KEY_SELECTED = "selected_profile"
        private const val KEY_HISTORY = "connection_history"
        private const val MAX_HISTORY = 50
    }

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun isFavorite(profileId: String): Boolean {
        if (profileId.isBlank()) return false
        return getFavoriteIds().contains(profileId)
    }

    @Synchronized
    fun getFavoriteIds(): Set<String> {
        return prefs.getStringSet(KEY_FAVORITES, emptySet())
            ?.toSet()
            ?: emptySet()
    }

    @Synchronized
    fun setFavorite(profileId: String, favorite: Boolean): Boolean {
        if (profileId.isBlank()) return false

        val favorites = getFavoriteIds().toMutableSet()

        if (favorite) {
            favorites.add(profileId)
        } else {
            favorites.remove(profileId)
        }

        return prefs.edit()
            .putStringSet(KEY_FAVORITES, favorites)
            .commit()
    }

    @Synchronized
    fun toggleFavorite(profileId: String): Boolean {
        if (profileId.isBlank()) return false

        val newValue = !isFavorite(profileId)

        check(setFavorite(profileId, newValue)) {
            "Gagal menyimpan server favorit."
        }

        return newValue
    }

    @Synchronized
    fun removeProfileData(profileId: String) {
        if (profileId.isBlank()) return

        val favorites = getFavoriteIds().toMutableSet()
        favorites.remove(profileId)

        val editor = prefs.edit()
            .putStringSet(KEY_FAVORITES, favorites)

        if (getSelectedProfileId() == profileId) {
            editor.remove(KEY_SELECTED)
        }

        val history = getHistory()
            .filterNot { it.profileId == profileId }

        editor.putString(KEY_HISTORY, historyToJson(history))
        check(editor.commit()) {
            "Gagal membersihkan data server."
        }
    }

    @Synchronized
    fun saveSelectedProfile(profileId: String?): Boolean {
        val editor = prefs.edit()

        if (profileId.isNullOrBlank()) {
            editor.remove(KEY_SELECTED)
        } else {
            editor.putString(KEY_SELECTED, profileId)
        }

        return editor.commit()
    }

    fun getSelectedProfileId(): String? {
        return prefs.getString(KEY_SELECTED, null)
    }

    @Synchronized
    fun addHistory(
        profileId: String,
        profileName: String,
        connectedAt: Long,
        disconnectedAt: Long,
        successful: Boolean
    ): Boolean {
        if (profileId.isBlank() || profileName.isBlank()) {
            return false
        }

        val history = getHistory().toMutableList()

        history.add(
            0,
            VpnConnectionHistory(
                profileId = profileId,
                profileName = profileName,
                connectedAt = connectedAt,
                disconnectedAt = disconnectedAt,
                successful = successful
            )
        )

        val limitedHistory = history.take(MAX_HISTORY)

        return prefs.edit()
            .putString(KEY_HISTORY, historyToJson(limitedHistory))
            .commit()
    }

    @Synchronized
    fun getHistory(): List<VpnConnectionHistory> {
        val raw = prefs.getString(KEY_HISTORY, "[]") ?: "[]"

        return runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<VpnConnectionHistory>()

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue

                val profileId = item.optString("profileId").trim()
                val profileName = item.optString("profileName").trim()

                if (profileId.isBlank() || profileName.isBlank()) {
                    continue
                }

                result.add(
                    VpnConnectionHistory(
                        profileId = profileId,
                        profileName = profileName,
                        connectedAt = item.optLong("connectedAt", 0L),
                        disconnectedAt = item.optLong("disconnectedAt", 0L),
                        successful = item.optBoolean("successful", false)
                    )
                )
            }

            result.take(MAX_HISTORY)
        }.getOrElse {
            emptyList()
        }
    }

    @Synchronized
    fun clearHistory(): Boolean {
        return prefs.edit()
            .remove(KEY_HISTORY)
            .commit()
    }

    private fun historyToJson(
        history: List<VpnConnectionHistory>
    ): String {
        val array = JSONArray()

        history.take(MAX_HISTORY).forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("profileId", entry.profileId)
                    put("profileName", entry.profileName)
                    put("connectedAt", entry.connectedAt)
                    put("disconnectedAt", entry.disconnectedAt)
                    put("successful", entry.successful)
                }
            )
        }

        return array.toString()
    }
}
