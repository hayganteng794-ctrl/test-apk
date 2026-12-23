
package id.ngewed.free

import android.content.Intent
import android.net.Uri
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

        var selectedId by remember { mutableStateOf<String?>(null) }
        var status by remember { mutableStateOf("Disconnected") }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        var showNameDialog by remember { mutableStateOf(false) }
        var pendingConfig by remember { mutableStateOf("") }
        var pendingName by remember { mutableStateOf("") }
        var selectedFileName by remember { mutableStateOf("") }

        fun refreshProfiles() {
            profiles = try {
                multiStore.getProfiles()
            } catch (e: Exception) {
                message = "Gagal membaca profil: ${e.message}"
                emptyList()
            }

            if (selectedId == null ||
                profiles.none { it.id == selectedId }
            ) {
                selectedId = profiles.firstOrNull()?.id
            }
        }

        LaunchedEffect(Unit) {
            refreshProfiles()

            // Migrasi konfigurasi lama agar tidak hilang.
            if (profiles.isEmpty()) {
                try {
                    val old = secureStore.load()
                    if (old != null) {
                        multiStore.addProfile(old.second, old.first)
                        refreshProfiles()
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

        val importLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            if (uri != null) {
                lifecycleScope.launch {
                    try {
                        val content = withContext(Dispatchers.IO) {
                            contentResolver.openInputStream(uri)
                                ?.bufferedReader()
                                ?.use { it.readText() }
                                ?: throw Exception("File tidak dapat dibaca")
                        }

                        if (!content.contains("[Interface]") ||
                            !content.contains("[Peer]")
                        ) {
                            throw Exception("File bukan konfigurasi WireGuard yang valid")
                        }

                        pendingConfig = content
                        pendingName = selectedFileName
                        showNameDialog = true

                    } catch (e: Exception) {
                        message = e.message ?: "Gagal mengimpor konfigurasi"
                    }
                }
            }
        }

        if (showNameDialog) {
            AlertDialog(
                onDismissRequest = { showNameDialog = false },
                title = { Text("Nama server VPN") },
                text = {
                    OutlinedTextField(
                        value = pendingName,
                        onValueChange = { pendingName = it },
                        label = { Text("Contoh: Proton SG") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            try {
                                multiStore.addProfile(
                                    pendingName,
                                    pendingConfig
                                )
                                refreshProfiles()
                                selectedId = profiles.lastOrNull()?.id
                                    ?: selectedId
                                message = "Server berhasil ditambahkan"
                                showNameDialog = false
                            } catch (e: Exception) {
                                message = e.message ?: "Gagal menyimpan server"
                            }
                        }
                    ) {
                        Text("Simpan")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showNameDialog = false }
                    ) {
                        Text("Batal")
                    }
                }
            )
        }

        val selectedProfile = profiles.firstOrNull {
            it.id == selectedId
        }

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

            Text(
                "Server tersimpan: ${profiles.size}",
                style = MaterialTheme.typography.bodyMedium
            )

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
                modifier = Modifier.fillMaxWidth()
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
                items(profiles, key = { it.id }) { profile ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!busy &&
                                    !status.contains("UP", ignoreCase = true)
                                ) {
                                    selectedId = profile.id
                                    try {
                                        wireGuard.loadConfig(profile.config)
                                        message = "Server ${profile.name} dipilih"
                                    } catch (e: Exception) {
                                        message = e.message ?: "Gagal memilih server"
                                    }
                                } else {
                                    message = "Putuskan VPN sebelum mengganti server"
                                }
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedId == profile.id,
                            onClick = {
                                if (!busy &&
                                    !status.contains("UP", ignoreCase = true)
                                ) {
                                    selectedId = profile.id
                                    try {
                                        wireGuard.loadConfig(profile.config)
                                        message = "Server ${profile.name} dipilih"
                                    } catch (e: Exception) {
                                        message = e.message ?: "Gagal memilih server"
                                    }
                                } else {
                                    message = "Putuskan VPN sebelum mengganti server"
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
                            onClick = {
                                if (status.contains("UP", ignoreCase = true)) {
                                    message = "Putuskan VPN sebelum menghapus server"
                                } else {
                                    multiStore.removeProfile(profile.id)
                                    refreshProfiles()
                                    message = "Server dihapus"
                                }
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
                    "Server aktif dipilih: ${it.name}"
                } ?: "Belum ada server dipilih"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (selectedProfile == null) {
                            message = "Import dan pilih server terlebih dahulu"
                            return@Button
                        }

                        if (busy) return@Button

                        busy = true
                        lifecycleScope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    wireGuard.loadConfig(selectedProfile.config)
                                    wireGuard.connect()
                                }
                                status = "Connected"
                                message = "VPN berhasil dihubungkan"
                            } catch (e: Exception) {
                                message = e.message ?: "Gagal menghubungkan VPN"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !busy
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
                                status = "Disconnected"
                                message = "VPN diputus"
                            } catch (e: Exception) {
                                message = e.message ?: "Gagal memutus VPN"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !busy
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
