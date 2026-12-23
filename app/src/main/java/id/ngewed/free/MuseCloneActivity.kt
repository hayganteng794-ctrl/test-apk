
package id.ngewed.free

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.net.Uri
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        loadClones()

        setContent {
            MaterialTheme {
                var cloneName by remember { mutableStateOf("") }
                var cloneUrl by remember { mutableStateOf("") }
                var error by remember { mutableStateOf("") }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "MUSE AI MULTI CLONE",
                        style = MaterialTheme.typography.headlineSmall
                    )

                    Text("Kelola beberapa profil Muse AI.")

                    OutlinedTextField(
                        value = cloneName,
                        onValueChange = { cloneName = it },
                        label = { Text("Nama clone") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = cloneUrl,
                        onValueChange = { cloneUrl = it },
                        label = { Text("URL Muse AI") },
                        placeholder = { Text("https://example.com") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val name = cloneName.trim()
                            var url = cloneUrl.trim()

                            if (name.isBlank()) {
                                error = "Nama clone wajib diisi."
                            } else {
                                if (!url.startsWith("https://") &&
                                    !url.startsWith("http://")) {
                                    url = "https://$url"
                                }

                                val parsed = runCatching {
                                    Uri.parse(url)
                                }.getOrNull()

                                if (parsed == null ||
                                    parsed.host.isNullOrBlank() ||
                                    parsed.scheme !in listOf("https", "http")) {
                                    error = "URL tidak valid."
                                } else {
                                    clones.add(
                                        MuseClone(
                                            id = "muse_" + UUID.randomUUID()
                                                .toString().replace("-", ""),
                                            name = name,
                                            url = url
                                        )
                                    )

                                    saveClones()
                                    cloneName = ""
                                    cloneUrl = ""
                                    error = ""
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
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    HorizontalDivider()

                    Text("Daftar Clone (${clones.size})")

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(clones, key = { it.id }) { clone ->
                            Card(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        clone.name,
                                        style = MaterialTheme.typography.titleMedium
                                    )

                                    Text(
                                        clone.url,
                                        style = MaterialTheme.typography.bodySmall
                                    )

                                    Button(
                                        onClick = {
                                            val intent = Intent(
                                                this@MuseCloneActivity,
                                                MuseWebActivity::class.java
                                            )

                                            intent.putExtra("profile_id", clone.id)
                                            intent.putExtra("clone_name", clone.name)
                                            intent.putExtra("clone_url", clone.url)

                                            startActivity(intent)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Buka Clone")
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            clones.remove(clone)
                                            saveClones()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Hapus dari daftar")
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { finish() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Kembali")
                    }
                }
            }
        }
    }

    private fun loadClones() {
        clones.clear()

        val raw = prefs.getString("items", "[]") ?: "[]"

        runCatching {
            val array = JSONArray(raw)

            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)

                clones.add(
                    MuseClone(
                        id = item.getString("id"),
                        name = item.getString("name"),
                        url = item.getString("url")
                    )
                )
            }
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

        prefs.edit()
            .putString("items", array.toString())
            .apply()
    }
}
