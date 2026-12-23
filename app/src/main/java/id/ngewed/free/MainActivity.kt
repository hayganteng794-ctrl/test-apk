
package id.ngewed.free

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.wireguard.android.backend.Tunnel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var wireGuard: WireGuardController
    private lateinit var secureStore: SecureConfigStore

    private var configText by mutableStateOf("")
    private var configName by mutableStateOf("Belum ada konfigurasi")
    private var status by mutableStateOf("Belum terhubung")
    private var busy by mutableStateOf(false)

    private val vpnPermission =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                connectNow()
            } else {
                status = "Izin VPN ditolak"
            }
        }

    private val importConfig =
        registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                try {
                    val imported = contentResolver
                        .openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                        ?: error("File konfigurasi tidak dapat dibaca.")

                    wireGuard.loadConfig(imported)

                    configText = imported
                    configName = uri.lastPathSegment
                        ?.substringAfterLast('/')
                        ?: "WireGuard.conf"

                    secureStore.save(configText, configName)

                    status = "Konfigurasi berhasil diimpor"

                } catch (e: Exception) {
                    status = e.message ?: "Gagal membaca konfigurasi"
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        wireGuard = WireGuardController(applicationContext)
        secureStore = SecureConfigStore(applicationContext)

        try {
            secureStore.load()?.let { (savedConfig, savedName) ->
                wireGuard.loadConfig(savedConfig)
                configText = savedConfig
                configName = savedName
                status = "Konfigurasi tersimpan siap digunakan"
            }
        } catch (_: Exception) {
            status = "Konfigurasi tidak dapat dibuka. Silakan impor ulang."
        }

        setContent {
            MaterialTheme {
                var selectedTab by remember {
                    mutableIntStateOf(0)
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),

                    bottomBar = {
                        NavigationBar {

                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = {
                                    Text(
                                        "🗂️",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                },
                                label = null
                            )

                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = {
                                    Text(
                                        "🛡️",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                },
                                label = null
                            )
                        }
                    }
                ) { innerPadding ->

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .verticalScroll(rememberScrollState())
                            .padding(22.dp),

                        verticalArrangement =
                            Arrangement.spacedBy(18.dp)
                    ) {

                        Text(
                            "NGEWED FREE",
                            style = MaterialTheme.typography.headlineMedium
                        )

                        Text(
                            "Clone AI & VPN pribadi"
                        )

                        HorizontalDivider()

                        if (selectedTab == 0) {

                            Text(
                                "MUSE AI",
                                style = MaterialTheme.typography.titleLarge
                            )

                            Card(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement =
                                        Arrangement.spacedBy(10.dp)
                                ) {

                                    Text(
                                        "Muse AI Multi Clone",
                                        style = MaterialTheme.typography.titleMedium
                                    )

                                    Text(
                                        "Kelola beberapa profil Muse AI " +
                                        "dengan sesi login terpisah."
                                    )

                                    Button(
                                        onClick = {
                                            startActivity(
                                                Intent(
                                                    this@MainActivity,
                                                    MuseCloneActivity::class.java
                                                )
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Buka Muse AI Multi Clone")
                                    }
                                }
                            }

                        } else {

                            Text(
                                "MULTI VPN",
                                style = MaterialTheme.typography.titleLarge
                            )

                            Card(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement =
                                        Arrangement.spacedBy(10.dp)
                                ) {

                                    Text(
                                        configName,
                                        style = MaterialTheme.typography.titleMedium
                                    )

                                    Text(
                                        status,
                                        color =
                                            if (status.contains("Aktif"))
                                                MaterialTheme.colorScheme.primary
                                            else
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Button(
                                        onClick = {
                                            importConfig.launch(
                                                arrayOf(
                                                    "text/*",
                                                    "application/octet-stream"
                                                )
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Import WireGuard (.conf)")
                                    }

                                    Button(
                                        onClick = {
                                            requestConnect()
                                        },
                                        enabled =
                                            configText.isNotBlank() && !busy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            if (busy) "Memproses..."
                                            else "Connect"
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            disconnectNow()
                                        },
                                        enabled = !busy,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Disconnect")
                                    }
                                }
                            }

                            Text(
                                "Informasi VPN",
                                style = MaterialTheme.typography.titleMedium
                            )

                            Text(
                                "Impor konfigurasi WireGuard dari Proton VPN. " +
                                "Pemilihan server dan negara mengikuti " +
                                "konfigurasi yang tersedia dari penyedia VPN."
                            )
                        }
                    }
                }
            }
        }
    }

    private fun requestConnect() {
        if (configText.isBlank()) {
            status = "Impor file .conf terlebih dahulu"
            return
        }

        val prepare = VpnService.prepare(this)

        if (prepare != null) {
            vpnPermission.launch(prepare)
        } else {
            connectNow()
        }
    }

    private fun connectNow() {
        busy = true
        status = "Menghubungkan..."

        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    wireGuard.connect()
                }

                status =
                    if (wireGuard.currentState() == Tunnel.State.UP)
                        "Aktif • WireGuard tersambung"
                    else
                        "Status: ${wireGuard.currentState()}"

            } catch (e: Exception) {
                status =
                    "Gagal: ${e.message ?: "Periksa konfigurasi dan jaringan"}"
            } finally {
                busy = false
            }
        }
    }

    private fun disconnectNow() {
        busy = true

        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    wireGuard.disconnect()
                }

                status = "Terputus"

            } catch (e: Exception) {
                status = "Gagal memutus: ${e.message}"
            } finally {
                busy = false
            }
        }
    }
}
