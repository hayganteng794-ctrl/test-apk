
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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

    private var loadError: String = ""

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

        NgewedSettings.initialize(this)
        loadClones()

        setContent {
            NgewedTheme {
                val compact = NgewedIsCompact()

                val horizontalPadding = if (compact) 10.dp else 14.dp
                val verticalPadding = if (compact) 6.dp else 10.dp
                val itemSpacing = if (compact) 7.dp else 10.dp
                val cardPadding = if (compact) 9.dp else 12.dp

                var cloneName by rememberSaveable {
                    mutableStateOf("")
                }

                var cloneUrl by rememberSaveable {
                    mutableStateOf("")
                }

                var error by rememberSaveable {
                    mutableStateOf(loadError)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .imePadding(),
                    contentPadding = PaddingValues(
                        horizontal = horizontalPadding,
                        vertical = verticalPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(itemSpacing)
                ) {

                    item {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "MUSE AI",
                                style = MaterialTheme.typography.headlineSmall
                            )

                            Text(
                                text = "Kelola semua profil clone dalam satu tempat.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    item {
                        NgewedSettingsPanel()
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(cardPadding),
                                verticalArrangement = Arrangement.spacedBy(
                                    if (compact) 6.dp else 8.dp
                                )
                            ) {
                                Text(
                                    text = "Tambah Clone",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                OutlinedTextField(
                                    value = cloneName,
                                    onValueChange = {
                                        cloneName = it.take(MAX_NAME_LENGTH)
                                        error = ""
                                    },
                                    label = {
                                        Text("Nama clone")
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        imeAction = ImeAction.Next
                                    )
                                )

                                OutlinedTextField(
                                    value = cloneUrl,
                                    onValueChange = {
                                        cloneUrl = it.take(MAX_URL_LENGTH)
                                        error = ""
                                    },
                                    label = {
                                        Text("URL Muse AI")
                                    },
                                    placeholder = {
                                        Text("https://example.com")
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Done
                                    )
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
                                                it.name.equals(
                                                    name,
                                                    ignoreCase = true
                                                )
                                            } -> {
                                                error = "Nama clone sudah digunakan."
                                            }

                                            else -> {
                                                val url = normalizeHttpsUrl(inputUrl)

                                                if (url == null) {
                                                    error = "URL tidak valid. Gunakan HTTPS."
                                                } else {
                                                    val newClone = MuseClone(
                                                        id = "muse_" +
                                                            UUID.randomUUID()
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
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = if (compact) 40.dp else 44.dp)
                                ) {
                                    Text("Tambah Clone")
                                }

                                if (error.isNotBlank()) {
                                    Text(
                                        text = error,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Daftar Clone",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                text = "${clones.size} profil",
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
                                    text = "Belum ada clone. Tambahkan profil pertama di atas.",
                                    modifier = Modifier.padding(cardPadding),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    items(
                        items = clones,
                        key = { it.id }
                    ) { clone ->

                        Card(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(cardPadding),
                                verticalArrangement = Arrangement.spacedBy(
                                    if (compact) 5.dp else 7.dp
                                )
                            ) {
                                Text(
                                    text = clone.name,
                                    style = MaterialTheme.typography.titleMedium
                                )

                                Text(
                                    text = clone.url,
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
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = if (compact) 38.dp else 42.dp)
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
                                                error = ""
                                            } catch (e: Exception) {
                                                clones.add(index, removed)
                                                error = "Gagal menghapus clone."
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = if (compact) 36.dp else 40.dp)
                                ) {
                                    Text("Hapus dari daftar")
                                }
                            }
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = {
                                finish()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .heightIn(min = 42.dp)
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
        loadError = ""

        val raw = try {
            prefs.getString(PREF_ITEMS, null)
        } catch (e: Exception) {
            loadError = "Data clone tidak dapat dibaca. Data asli tidak diubah."
            return
        }

        if (raw == null) {
            clones.clear()
            return
        }

        val loaded = try {
            val array = JSONArray(raw)
            val result = mutableListOf<MuseClone>()
            val usedIds = mutableSetOf<String>()
            val usedNames = mutableSetOf<String>()

            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i)
                    ?: throw IllegalStateException(
                        "Data clone nomor ${i + 1} tidak valid."
                    )

                val id = item.optString("id").trim()
                val name = item.optString("name").trim()
                val originalUrl = item.optString("url").trim()

                require(
                    id.isNotBlank() &&
                    name.isNotBlank() &&
                    name.length <= MAX_NAME_LENGTH
                ) {
                    "Data clone nomor ${i + 1} tidak lengkap."
                }

                require(usedIds.add(id)) {
                    "ID clone duplikat ditemukan."
                }

                require(usedNames.add(name.lowercase())) {
                    "Nama clone duplikat ditemukan."
                }

                val url = normalizeHttpsUrl(originalUrl)
                    ?: throw IllegalStateException(
                        "URL clone '$name' tidak valid."
                    )

                result.add(
                    MuseClone(
                        id = id,
                        name = name,
                        url = url
                    )
                )
            }

            result
        } catch (e: Exception) {
            loadError = "Data clone bermasalah: ${
                e.message ?: "format tidak valid"
            }. Data asli tetap dipertahankan."
            return
        }

        clones.clear()
        clones.addAll(loaded)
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
