
package id.ngewed.free

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class MuseClone(
    val id: String,
    val name: String,
    val url: String
)

class MuseCloneActivity : ComponentActivity() {

    private val clones = mutableStateListOf<MuseClone>()

    private val prefs by lazy {
        getSharedPreferences("muse_clones", Context.MODE_PRIVATE)
    }

    companion object {
        private const val PREF_ITEMS = "items"
        private const val MAX_NAME_LENGTH = 40
        private const val MAX_URL_LENGTH = 2048
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadClones()

        setContent {
            MaterialTheme {
                var cloneName by remember { mutableStateOf("") }
                var cloneUrl by remember { mutableStateOf("") }
                var error by remember { mutableStateOf("") }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                    contentPadding = PaddingValues(
                        horizontal = 16.dp,
                        vertical = 14.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            "MUSE AI",
                            style = MaterialTheme.typography.headlineMedium
                        )

                        Spacer(Modifier.height(4.dp))

                        Text(
                            "Kelola semua profil clone dalam satu tempat.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "Tambah Clone",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                OutlinedTextField(
                                    value = cloneName,
                                    onValueChange = {
                                        cloneName = it.take(MAX_NAME_LENGTH)
                                    },
                                    label = { Text("Nama clone") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                OutlinedTextField(
                                    value = cloneUrl,
                                    onValueChange = {
                                        cloneUrl = it.take(MAX_URL_LENGTH)
                                    },
                                    label = { Text("URL Muse AI") },
                                    placeholder = {
                                        Text("https://example.com")
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                Button(
                                    onClick = {
                                        val name = cloneName.trim()
                                        val inputUrl = cloneUrl.trim()

                                        when {
                                            name.isBlank() -> {
                                                error = "Nama clone wajib diisi."
                                            }

                                            inputUrl.isBlank() -> {
                                                error = "URL wajib diisi."
                                            }

                                            clones.any {
                                                it.name.equals(name, ignoreCase = true)
                                            } -> {
                                                error = "Nama clone sudah digunakan."
                                            }

                                            else -> {
                                                val url = normalizeHttpsUrl(inputUrl)

                                                if (url == null) {
                                                    error = "URL tidak valid. Gunakan HTTPS."
                                                } else {
                                                    val newClone = MuseClone(
                                                        id = "muse_" + UUID.randomUUID()
                                                            .toString()
                                                            .replace("-", ""),
                                                        name = name,
                                                        url = url
                                                    )

                                                    clones.add(newClone)

                                                    try {
                                                        saveClones()
                                                        cloneName = ""
                                                        cloneUrl = ""
                                                        error = ""
                                                    } catch (e: Exception) {
                                                        clones.remove(newClone)
                                                        error = e.message
                                                            ?: "Gagal menyimpan clone."
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Tambah Clone")
                                }

                                if (error.isNotBlank()) {
                                    Text(
                                        error,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Daftar Clone",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                "${clones.size} profil",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (clones.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "Belum ada clone. Tambahkan profil pertama di atas.",
                                    modifier = Modifier.padding(16.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    items(clones, key = { it.id }) { clone ->
                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                Text(
                                    clone.name,
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(
                                    clone.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Button(
                                    onClick = {
                                        val intent = Intent(
                                            this@MuseCloneActivity,
                                            MuseWebActivity::class.java
                                        ).apply {
                                            putExtra("profile_id", clone.id)
                                            putExtra("clone_name", clone.name)
                                            putExtra("clone_url", clone.url)
                                        }

                                        startActivity(intent)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Buka Clone")
                                }

                                OutlinedButton(
                                    onClick = {
                                        val index = clones.indexOfFirst {
                                            it.id == clone.id
                                        }

                                        if (index >= 0) {
                                            val removed = clones.removeAt(index)

                                            try {
                                                saveClones()
                                            } catch (e: Exception) {
                                                clones.add(index, removed)
                                                error = "Gagal menghapus clone."
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Hapus dari daftar")
                                }
                            }
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = { finish() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                            Text("Kembali")
                        }
                    }
                }
            }
        }
    }

    private fun normalizeHttpsUrl(input: String): String? {
        val candidate = if (
            input.startsWith("https://", true) ||
            input.startsWith("http://", true)
        ) {
            input
        } else {
            "https://$input"
        }

        if (candidate.length > MAX_URL_LENGTH) return null

        if (candidate.any {
            it.isWhitespace() || it.isISOControl()
        }) {
            return null
        }

        return runCatching {
            val uri = Uri.parse(candidate)

            if (
                !uri.isHierarchical ||
                !uri.scheme.equals("https", true) ||
                uri.host.isNullOrBlank() ||
                uri.userInfo != null ||
                uri.port == 0 ||
                uri.port > 65535
            ) {
                return null
            }

            uri.normalizeScheme().toString()
        }.getOrNull()
    }

    private fun loadClones() {
        val raw = prefs.getString(PREF_ITEMS, "[]") ?: "[]"

        val loaded = runCatching {
            val array = JSONArray(raw)
            val result = mutableListOf<MuseClone>()
            val usedIds = mutableSetOf<String>()
            val usedNames = mutableSetOf<String>()

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue

                val id = item.optString("id").trim()
                val name = item.optString("name").trim()
                val originalUrl = item.optString("url").trim()

                if (
                    id.isBlank() ||
                    name.isBlank() ||
                    name.length > MAX_NAME_LENGTH ||
                    id in usedIds ||
                    name.lowercase() in usedNames
                ) {
                    continue
                }

                val url = normalizeHttpsUrl(originalUrl) ?: continue

                result.add(
                    MuseClone(
                        id = id,
                        name = name,
                        url = url
                    )
                )

                usedIds.add(id)
                usedNames.add(name.lowercase())
            }

            result
        }.getOrElse {
            emptyList()
        }

        clones.clear()
        clones.addAll(loaded)

        if (loaded.isEmpty() && raw != "[]") {
            saveClones()
        }
    }

    private fun saveClones() {
        val array = JSONArray()

        clones.forEach { clone ->
            array.put(
                JSONObject().apply {
                    put("id", clone.id)
                    put("name", clone.name)
                    put("url", clone.url)
                }
            )
        }

        check(
            prefs.edit()
                .putString(PREF_ITEMS, array.toString())
                .commit()
        ) {
            "Gagal menyimpan daftar clone."
        }
    }
}
