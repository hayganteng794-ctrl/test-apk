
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.util.Date

class MainActivity : ComponentActivity() {

    private lateinit var wireGuard: WireGuardController
    private lateinit var multiStore: MultiVpnConfigStore
    private lateinit var secureStore: SecureConfigStore
    private lateinit var vpnManager: VpnManagerStore
    private lateinit var autoReconnectManager: VpnAutoReconnectManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        NgewedSettings.initialize(this)

        val app = application as NgewedApplication

        wireGuard = app.wireGuardController
        multiStore = app.multiVpnStore
        secureStore = SecureConfigStore(this)
        vpnManager = app.vpnManagerStore
        autoReconnectManager = app.autoReconnectManager

        setContent {
            NgewedTheme {
                MainScreen()
            }
        }
    }

    @Composable
    private fun MainScreen() {
        val pagerState = rememberPagerState(pageCount = { 2 })
        val scope = rememberCoroutineScope()

        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = pagerState.currentPage == 0,
                        onClick = {
                            scope.launch {
                                if (NgewedShouldReduceAnimations()) {
                                    pagerState.scrollToPage(0)
                                } else {
                                    pagerState.animateScrollToPage(0)
                                }
                            }
                        },
                        icon = {
                            Icon(
                                Icons.Default.Apps,
                                contentDescription = "Clone"
                            )
                        },
                        label = null
                    )

                    NavigationBarItem(
                        selected = pagerState.currentPage == 1,
                        onClick = {
                            scope.launch {
                                if (NgewedShouldReduceAnimations()) {
                                    pagerState.scrollToPage(1)
                                } else {
                                    pagerState.animateScrollToPage(1)
                                }
                            }
                        },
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

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) { page ->
                when (page) {
                    0 -> CloneScreen()
                    1 -> VpnScreen()
                }
            }
        }
    }

    @Composable
    private fun CloneScreen() {
        val compact = NgewedIsCompact()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = if (compact) 10.dp else 16.dp,
                    vertical = if (compact) 10.dp else 18.dp
                ),
            verticalArrangement = Arrangement.spacedBy(
                if (compact) 8.dp else 12.dp
            )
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
                Icon(
                    Icons.Default.Apps,
                    contentDescription = null
                )

                Spacer(Modifier.width(8.dp))

                Text("Buka Multi Clone")
            }

            NgewedSettingsPanel()
        }
    }

    @Composable
    private fun VpnScreen() {
        val compact = NgewedIsCompact()

        var profiles by remember {
            mutableStateOf<List<VpnProfile>>(emptyList())
        }

        var selectedId by remember {
            mutableStateOf<String?>(null)
        }

        var favoriteIds by remember {
            mutableStateOf(vpnManager.getFavoriteIds())
        }

        var history by remember {
            mutableStateOf(vpnManager.getHistory())
        }

        var showHistory by remember {
            mutableStateOf(false)
        }

        var connectedAt by remember {
            mutableLongStateOf(0L)
        }

        var status by remember {
            mutableStateOf("DOWN")
        }

        var busy by remember {
            mutableStateOf(false)
        }

        var autoReconnect by remember {
            mutableStateOf(autoReconnectManager.isEnabled())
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

        suspend fun refreshProfiles() {
            val loaded = withContext(Dispatchers.IO) {
                multiStore.getProfiles()
            }

            profiles = loaded

            val savedId = vpnManager.getSelectedProfileId()

            selectedId = when {
                loaded.any { it.id == selectedId } -> selectedId
                loaded.any { it.id == savedId } -> savedId
                else -> loaded.firstOrNull()?.id
            }

            favoriteIds = vpnManager.getFavoriteIds()
        }

        fun connectNow() {
            val profile = profiles.firstOrNull {
                it.id == selectedId
            }

            if (profile == null) {
                message = "Pilih server VPN terlebih dahulu."
                return
            }

            if (busy) return

            autoReconnectManager.onUserRequestedConnect()

            busy = true
            message = "Menghubungkan VPN..."

            lifecycleScope.launch {
                try {
                    val newState = withContext(Dispatchers.IO) {
                        wireGuard.loadConfig(profile.config)
                        wireGuard.connect()
                        wireGuard.currentState()
                    }

                    status = newState.toString()

                    if (newState == Tunnel.State.UP) {
                        connectedAt = System.currentTimeMillis()
                        vpnManager.saveSelectedProfile(profile.id)
                        message = "VPN berhasil dihubungkan."
                    } else {
                        message = "VPN belum berhasil terhubung."
                    }

                } catch (e: Exception) {
                    message = e.message
                        ?: "Gagal menghubungkan VPN."

                    status = try {
                        withContext(Dispatchers.IO) {
                            wireGuard.currentState().toString()
                        }
                    } catch (_: Exception) {
                        "DOWN"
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
                    message = "Izin VPN belum diberikan."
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
                                val text = contentResolver
                                    .openInputStream(uri)
                                    ?.bufferedReader(Charsets.UTF_8)
                                    ?.use { it.readText() }
                                    ?: throw Exception(
                                        "File tidak dapat dibaca."
                                    )

                                require(text.length <= 1_048_576) {
                                    "Ukuran konfigurasi maksimal 1 MB."
                                }

                                Config.parse(
                                    ByteArrayInputStream(
                                        text.toByteArray(Charsets.UTF_8)
                                    )
                                )

                                text
                            }

                            pendingConfig = content
                            pendingName = "WireGuard ${profiles.size + 1}"
                            showNameDialog = true
                            message = "Konfigurasi valid."

                        } catch (e: Exception) {
                            message = e.message
                                ?: "Konfigurasi WireGuard tidak valid."
                        }
                    }
                }
            }

        LaunchedEffect(Unit) {
            try {
                refreshProfiles()
            } catch (e: Exception) {
                message = "Gagal membaca profil: ${e.message}"
            }

            status = try {
                withContext(Dispatchers.IO) {
                    wireGuard.currentState().toString()
                }
            } catch (_: Exception) {
                "DOWN"
            }

            if (profiles.isEmpty()) {
                try {
                    val old = withContext(Dispatchers.IO) {
                        secureStore.load()
                    }

                    if (old != null) {
                        withContext(Dispatchers.IO) {
                            multiStore.addProfile(
                                old.second,
                                old.first
                            )
                        }

                        refreshProfiles()
                        message = "Konfigurasi lama berhasil dipindahkan."
                    }
                } catch (e: Exception) {
                    message = "Migrasi profil lama gagal: ${e.message}"
                }
            }
        }

        // Pantau status WireGuard agar perubahan dari Android ikut terlihat.
        LaunchedEffect(Unit) {
            while (true) {
                delay(1500)

                if (!busy) {
                    val latestStatus = withContext(Dispatchers.IO) {
                        runCatching {
                            wireGuard.currentState().toString()
                        }.getOrDefault("DOWN")
                    }

                    if (status != latestStatus) {
                        status = latestStatus

                        if (
                            latestStatus.equals("UP", ignoreCase = true) &&
                            connectedAt == 0L
                        ) {
                            connectedAt = System.currentTimeMillis()
                        }
                    }
                }
            }
        }

        if (showHistory) {
            AlertDialog(
                onDismissRequest = {
                    showHistory = false
                },
                title = {
                    Text("Riwayat VPN")
                },
                text = {
                    if (history.isEmpty()) {
                        Text("Belum ada riwayat koneksi.")
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 350.dp)
                        ) {
                            items(
                                items = history,
                                key = {
                                    "${it.profileId}_${it.connectedAt}"
                                }
                            ) { item ->

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        item.profileName,
                                        style = MaterialTheme.typography.titleSmall
                                    )

                                    Text(
                                        if (item.successful) {
                                            "Berhasil"
                                        } else {
                                            "Gagal"
                                        },
                                        style = MaterialTheme.typography.bodySmall
                                    )

                                    Text(
                                        java.text.DateFormat
                                            .getDateTimeInstance()
                                            .format(Date(item.connectedAt)),
                                        style = MaterialTheme.typography.bodySmall
                                    )

                                    if (item.disconnectedAt > 0L) {
                                        Text(
                                            "Durasi: ${
                                                ((item.disconnectedAt - item.connectedAt)
                                                    .coerceAtLeast(0L) / 1000L)
                                            } detik",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }

                                HorizontalDivider()
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = history.isNotEmpty(),
                        onClick = {
                            if (vpnManager.clearHistory()) {
                                history = emptyList()
                            } else {
                                message = "Gagal menghapus riwayat."
                            }
                        }
                    ) {
                        Text("Hapus Riwayat")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showHistory = false
                        }
                    ) {
                        Text("Tutup")
                    }
                }
            )
        }

        if (showNameDialog) {
            AlertDialog(
                onDismissRequest = {
                    if (!busy) {
                        showNameDialog = false
                    }
                },
                title = {
                    Text("Nama server VPN")
                },
                text = {
                    OutlinedTextField(
                        value = pendingName,
                        onValueChange = {
                            pendingName = it.take(60)
                        },
                        label = {
                            Text("Contoh: Proton SG")
                        },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = pendingName.isNotBlank() && !busy,
                        onClick = {
                            val name = pendingName.trim()

                            if (name.isEmpty()) {
                                message = "Nama server tidak boleh kosong."
                                return@TextButton
                            }

                            busy = true
                            message = "Mendeteksi negara server..."

                            lifecycleScope.launch {
                                try {
                                    val country = withContext(Dispatchers.IO) {
                                        VpnCountryDetector.detect(
                                            pendingConfig
                                        )
                                    }

                                    val added = withContext(Dispatchers.IO) {
                                        multiStore.addProfile(
                                            name,
                                            pendingConfig,
                                            country.code,
                                            country.name
                                        )
                                    }

                                    refreshProfiles()
                                    selectedId = added.id
                                    vpnManager.saveSelectedProfile(added.id)

                                    message = if (added.countryName != null) {
                                        "Server berhasil ditambahkan: ${added.countryName}."
                                    } else {
                                        "Server berhasil ditambahkan. Negara belum terdeteksi."
                                    }

                                    showNameDialog = false

                                } catch (e: Exception) {
                                    message = e.message
                                        ?: "Gagal menyimpan server."
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    ) {
                        Text("Simpan")
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !busy,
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

        val connected = status.equals(
            "UP",
            ignoreCase = true
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = if (compact) 9.dp else 14.dp,
                    vertical = if (compact) 8.dp else 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(
                if (compact) 6.dp else 9.dp
            )
        ) {

            Text(
                "MULTI VPN",
                style = MaterialTheme.typography.headlineMedium
            )

            Text("Status: $status")
            Text("Server tersimpan: ${profiles.size}")

            VpnTrafficCard(
                controller = wireGuard,
                connected = connected
            )

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "Auto Reconnect",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text(
                            "Coba sambungkan kembali jika VPN terputus.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Switch(
                        checked = autoReconnect,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                autoReconnectManager.onUserRequestedConnect()
                            }

                            val saved =
                                autoReconnectManager.setEnabled(enabled)

                            if (saved) {
                                autoReconnect = enabled
                                message = if (enabled) {
                                    "Auto Reconnect diaktifkan."
                                } else {
                                    "Auto Reconnect dinonaktifkan."
                                }
                            } else {
                                message =
                                    "Gagal menyimpan pengaturan Auto Reconnect."
                            }
                        }
                    )
                }
            }

            Text(
                "Pemulihan setelah aplikasi dihentikan memerlukan Always-on VPN dari pengaturan Android.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedButton(
                onClick = {
                    history = vpnManager.getHistory()
                    showHistory = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    Icons.Default.History,
                    contentDescription = null
                )

                Spacer(Modifier.width(8.dp))

                Text("Riwayat Koneksi (${history.size})")
            }

            Button(
                onClick = {
                    if (!busy) {
                        importLauncher.launch(
                            arrayOf(
                                "application/octet-stream",
                                "text/plain",
                                "*/*"
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null
                )

                Spacer(Modifier.width(8.dp))

                Text("Import Konfigurasi VPN")
            }

            Text(
                "Daftar server",
                style = MaterialTheme.typography.titleMedium
            )

            if (profiles.isEmpty()) {
                Text(
                    "Belum ada server VPN. Import file WireGuard .conf terlebih dahulu."
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
            ) {
                items(
                    items = profiles.sortedWith(
                        compareByDescending<VpnProfile> {
                            it.id in favoriteIds
                        }
                    ),
                    key = { it.id }
                ) { profile ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                enabled = !busy && !connected
                            ) {
                                selectedId = profile.id
                                vpnManager.saveSelectedProfile(profile.id)
                                message = "${profile.name} dipilih."
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        RadioButton(
                            selected = selectedId == profile.id,
                            enabled = !busy && !connected,
                            onClick = {
                                selectedId = profile.id
                                vpnManager.saveSelectedProfile(profile.id)
                                message = "${profile.name} dipilih."
                            }
                        )

                        if (profile.countryCode != null) {
                            AsyncImage(
                                model = "https://flagcdn.com/w80/${profile.countryCode.lowercase()}.png",
                                contentDescription = "Bendera ${profile.countryName}",
                                modifier = Modifier.size(
                                    width = 42.dp,
                                    height = 28.dp
                                )
                            )
                        } else {
                            Surface(
                                modifier = Modifier.size(
                                    width = 42.dp,
                                    height = 28.dp
                                ),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("🌐")
                                }
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                profile.name,
                                style = MaterialTheme.typography.titleSmall
                            )

                            Text(
                                profile.countryName
                                    ?: "Negara tidak diketahui",
                                style = MaterialTheme.typography.bodySmall
                            )

                            Text(
                                if (profile.id in favoriteIds) {
                                    "WireGuard • Favorit"
                                } else {
                                    "WireGuard"
                                },
                                style = MaterialTheme.typography.labelSmall
                            )
                        }

                        IconButton(
                            enabled = !busy && !connected,
                            onClick = {
                                try {
                                    vpnManager.toggleFavorite(profile.id)
                                    favoriteIds = vpnManager.getFavoriteIds()
                                } catch (e: Exception) {
                                    message = e.message
                                        ?: "Gagal menyimpan favorit."
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (profile.id in favoriteIds) {
                                    Icons.Default.Star
                                } else {
                                    Icons.Default.StarBorder
                                },
                                contentDescription = "Favorit",
                                tint = if (profile.id in favoriteIds) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        IconButton(
                            enabled = !busy && !connected,
                            onClick = {
                                busy = true

                                lifecycleScope.launch {
                                    try {
                                        withContext(Dispatchers.IO) {
                                            multiStore.removeProfile(profile.id)
                                        }

                                        vpnManager.removeProfileData(profile.id)
                                        refreshProfiles()

                                        favoriteIds = vpnManager.getFavoriteIds()
                                        history = vpnManager.getHistory()

                                        message = "Server berhasil dihapus."

                                    } catch (e: Exception) {
                                        message = e.message
                                            ?: "Gagal menghapus server."
                                    } finally {
                                        busy = false
                                    }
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
                    "Server dipilih: ${it.name}"
                } ?: "Belum ada server dipilih"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                Button(
                    onClick = {
                        if (!busy) {
                            val permissionIntent =
                                VpnService.prepare(this@MainActivity)

                            if (permissionIntent != null) {
                                vpnPermissionLauncher.launch(permissionIntent)
                            } else {
                                connectNow()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !busy && !connected && selectedProfile != null
                ) {
                    Text("Connect")
                }

                OutlinedButton(
                    onClick = {
                        if (busy) return@OutlinedButton

                        busy = true
                        message = "Memutuskan VPN..."

                        lifecycleScope.launch {
                            try {
                                val newState = withContext(Dispatchers.IO) {
                                    wireGuard.disconnect()
                                    wireGuard.currentState()
                                }

                                status = newState.toString()

                                if (newState == Tunnel.State.DOWN) {
                                    autoReconnectManager.onUserDisconnected()
                                }

                                if (
                                    newState == Tunnel.State.DOWN &&
                                    connectedAt > 0L &&
                                    selectedProfile != null
                                ) {
                                    val saved = vpnManager.addHistory(
                                        profileId = selectedProfile.id,
                                        profileName = selectedProfile.name,
                                        connectedAt = connectedAt,
                                        disconnectedAt = System.currentTimeMillis(),
                                        successful = true
                                    )

                                    if (saved) {
                                        history = vpnManager.getHistory()
                                    }

                                    connectedAt = 0L
                                }

                                message = if (newState == Tunnel.State.DOWN) {
                                    "VPN berhasil diputus."
                                } else {
                                    "VPN masih aktif."
                                }

                            } catch (e: Exception) {
                                message = e.message
                                    ?: "Gagal memutus VPN."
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
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
