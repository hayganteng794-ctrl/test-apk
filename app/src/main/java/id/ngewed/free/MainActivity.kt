
package id.ngewed.free

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var wireGuard: WireGuardController
    private lateinit var multiStore: MultiVpnConfigStore
    private lateinit var secureStore: SecureConfigStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        wireGuard = WireGuardController(this)
        multiStore = MultiVpnConfigStore(this)
        secureStore = SecureConfigStore(this)

        setContent {
            MaterialTheme {
                MainScreen()
            }
        }
    }

    @Composable
    private fun MainScreen() {
        var selectedTab by remember { mutableIntStateOf(0) }

        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = {
                            Icon(
                                Icons.Default.Apps,
                                contentDescription = "Clone"
                            )
                        },
                        label = null
                    )

                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = {
                            Icon(
                                Icons.Default.Security,
                                contentDescription = "VPN"
                            )
                        },
                        label = null
                    )
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (selectedTab == 0) {
                    CloneScreen()
                } else {
                    VpnScreen()
                }
            }
        }
    }

    @Composable
    private fun CloneScreen() {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "NGEWED FREE",
                style = MaterialTheme.typography.headlineMedium
            )

            Text(
                "Muse AI Multi Clone",
                style = MaterialTheme.typography.titleMedium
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
                Icon(Icons.Default.Apps, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Buka Multi Clone")
            }
        }
    }

    @Composable
    private fun VpnScreen() {
        var profiles by remember {
            mutableStateOf<List<VpnProfile>>(emptyList())
        }

        var selectedId by remember {
            mutableStateOf<String?>(null)
        }

        var status by remember {
            mutableStateOf("Disconnected")
        }

        var busy by remember {
            mutableStateOf(false)
        }

        var message by remember {
            mutableStateOf("")
        }

        var showNameDialog by remember {
            mutableStateOf(false)
        }

        var pendingConfig by remember {
            mutableStateOf("")
        }

        var pendingName by remember {
            mutableStateOf("")
        }

        fun refreshProfiles(): List<VpnProfile> {
            val loaded = try {
                multiStore.getProfiles()
            } catch (e: Exception) {
                message = "Gagal membaca profil: ${e.message}"
                emptyList()
            }

            profiles = loaded

            if (selectedId == null ||
                loaded.none { it.id == selectedId }
            ) {
                selectedId = loaded.firstOrNull()?.id
            }

            return loaded
        }

        fun connectNow() {
            val profile = profiles.firstOrNull {
                it.id == selectedId
            }

            if (profile == null) {
                message = "Pilih server VPN terlebih dahulu"
                return
            }

            if (busy) return

            busy = true

            lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        wireGuard.loadConfig(profile.config)
                        wireGuard.connect()
                    }

                    status = wireGuard.currentState().toString()
                    message = "VPN berhasil dihubungkan"

                } catch (e: Exception) {
                    message = e.message ?: "Gagal menghubungkan VPN"

                    status = try {
                        wireGuard.currentState().toString()
                    } catch (_: Exception) {
                        "Disconnected"
                    }

                } finally {
                    busy = false
                }
            }
        }

        val vpnPermissionLauncher =
            rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    connectNow()
                } else {
                    message = "Izin VPN belum diberikan"
                }
            }

        val importLauncher =
            rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    lifecycleScope.launch {
                        try {
                            val content = withContext(Dispatchers.IO) {
                                contentResolver.openInputStream(uri)
                                    ?.bufferedReader()
                                    ?.use { it.readText() }
                                    ?: throw Exception(
                                        "File tidak dapat dibaca"
                                    )
                            }

                            if (!content.contains("[Interface]") ||
                                !content.contains("[Peer]")
                            ) {
                                throw Exception(
                                    "File bukan konfigurasi WireGuard yang valid"
                                )
                            }

                            pendingConfig = content
                            pendingName = "WireGuard ${profiles.size + 1}"
                            showNameDialog = true

                        } catch (e: Exception) {
                            message = e.message
                                ?: "Gagal mengimpor konfigurasi"
                        }
                    }
                }
            }

        LaunchedEffect(Unit) {
            val existingProfiles = refreshProfiles()

            // Migrasi konfigurasi lama hanya jika belum ada profil baru.
            if (existingProfiles.isEmpty()) {
                try {
                    val old = secureStore.load()

                    if (old != null) {
                        multiStore.addProfile(
                            old.second,
                            old.first
                        )

                        refreshProfiles()
                        message = "Konfigurasi lama berhasil dipindahkan"
                    }

                } catch (e: Exception) {
                    message = "Migrasi profil lama gagal: ${e.message}"
                }
            }

            status = try {
                wireGuard.currentState().toString()
            } catch (_: Exception) {
                "Disconnected"
            }
        }

        if (showNameDialog) {
            AlertDialog(
                onDismissRequest = {
                    showNameDialog = false
                },
                title = {
                    Text("Nama server VPN")
                },
                text = {
                    OutlinedTextField(
                        value = pendingName,
                        onValueChange = {
                            pendingName = it
                        },
                        label = {
                            Text("Contoh: Proton SG")
                        },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            try {
                                val added = multiStore.addProfile(
                                    pendingName,
                                    pendingConfig
                                )

                                refreshProfiles()
                                selectedId = added.id

                                wireGuard.loadConfig(added.config)

                                message = "Server berhasil ditambahkan"
                                showNameDialog = false

                            } catch (e: Exception) {
                                message = e.message
                                    ?: "Gagal menyimpan server"
                            }
                        }
                    ) {
                        Text("Simpan")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showNameDialog = false
                        }
                    ) {
                        Text("Batal")
                    }
                }
            )
        }

        val selectedProfile = profiles.firstOrNull {
            it.id == selectedId
        }

        val connected = status.contains(
            "UP",
            ignoreCase = true
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "MULTI VPN",
                style = MaterialTheme.typography.headlineMedium
            )

            Text("Status: $status")
            Text("Server tersimpan: ${profiles.size}")

            Button(
                onClick = {
                    importLauncher.launch(
                        arrayOf(
                            "application/octet-stream",
                            "text/plain",
                            "*/*"
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Import Konfigurasi VPN")
            }

            Text(
                "Daftar server",
                style = MaterialTheme.typography.titleMedium
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(
                    profiles,
                    key = { it.id }
                ) { profile ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!busy && !connected) {
                                    try {
                                        wireGuard.loadConfig(profile.config)
                                        selectedId = profile.id
                                        message = "${profile.name} dipilih"

                                    } catch (e: Exception) {
                                        message = e.message
                                            ?: "Gagal memilih server"
                                    }
                                } else {
                                    message =
                                        "Putuskan VPN sebelum mengganti server"
                                }
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedId == profile.id,
                            enabled = !busy && !connected,
                            onClick = {
                                if (!busy && !connected) {
                                    try {
                                        wireGuard.loadConfig(profile.config)
                                        selectedId = profile.id
                                        message = "${profile.name} dipilih"

                                    } catch (e: Exception) {
                                        message = e.message
                                            ?: "Gagal memilih server"
                                    }
                                } else {
                                    message =
                                        "Putuskan VPN sebelum mengganti server"
                                }
                            }
                        )

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(profile.name)

                            Text(
                                "WireGuard",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        IconButton(
                            enabled = !busy && !connected,
                            onClick = {
                                multiStore.removeProfile(profile.id)
                                refreshProfiles()
                                message = "Server dihapus"
                            }
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Hapus server"
                            )
                        }
                    }

                    HorizontalDivider()
                }
            }

            Text(
                selectedProfile?.let {
                    "Server dipilih: ${it.name}"
                } ?: "Belum ada server dipilih"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (busy) return@Button

                        val permissionIntent =
                            VpnService.prepare(this@MainActivity)

                        if (permissionIntent != null) {
                            vpnPermissionLauncher.launch(permissionIntent)
                        } else {
                            connectNow()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !busy && !connected
                ) {
                    Text("Connect")
                }

                OutlinedButton(
                    onClick = {
                        if (busy) return@OutlinedButton

                        busy = true

                        lifecycleScope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    wireGuard.disconnect()
                                }

                                status = "DOWN"
                                message = "VPN berhasil diputus"

                            } catch (e: Exception) {
                                message = e.message
                                    ?: "Gagal memutus VPN"

                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !busy && connected
                ) {
                    Text("Disconnect")
                }
            }

            if (busy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (message.isNotBlank()) {
                Text(message)
            }
        }
    }
}
