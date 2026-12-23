
package id.ngewed.free

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun VpnTrafficCard(
    controller: WireGuardController,
    connected: Boolean,
    modifier: Modifier = Modifier
) {
    var downloadSpeed by remember {
        mutableLongStateOf(0L)
    }

    var uploadSpeed by remember {
        mutableLongStateOf(0L)
    }

    var receivedTotal by remember {
        mutableLongStateOf(0L)
    }

    var sentTotal by remember {
        mutableLongStateOf(0L)
    }

    var handshake by remember {
        mutableLongStateOf(0L)
    }

    var statsAvailable by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(controller, connected) {
        downloadSpeed = 0L
        uploadSpeed = 0L
        receivedTotal = 0L
        sentTotal = 0L
        handshake = 0L
        statsAvailable = false

        if (connected) {
            var previousRx = 0L
            var previousTx = 0L
            var previousTime = 0L

            while (true) {
                delay(1000L)

                try {
                    val stats = withContext(Dispatchers.IO) {
                        controller.getTrafficStats()
                    }

                    val now = SystemClock.elapsedRealtime()

                    receivedTotal = stats.receivedBytes
                    sentTotal = stats.sentBytes
                    handshake = stats.latestHandshakeMillis
                    statsAvailable = true

                    if (previousTime > 0L && now > previousTime) {
                        val elapsedSeconds =
                            (now - previousTime) / 1000.0

                        val rxDifference =
                            (stats.receivedBytes - previousRx)
                                .coerceAtLeast(0L)

                        val txDifference =
                            (stats.sentBytes - previousTx)
                                .coerceAtLeast(0L)

                        downloadSpeed =
                            (rxDifference / elapsedSeconds).toLong()

                        uploadSpeed =
                            (txDifference / elapsedSeconds).toLong()
                    }

                    previousRx = stats.receivedBytes
                    previousTx = stats.sentBytes
                    previousTime = now

                } catch (_: Exception) {
                    statsAvailable = false
                    downloadSpeed = 0L
                    uploadSpeed = 0L
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "STATISTIK TRAFIK VPN",
                    style = MaterialTheme.typography.titleSmall
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "Download",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Text(
                            if (connected) {
                                "${formatTraffic(downloadSpeed)}/s"
                            } else {
                                "0 B/s"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Column {
                        Text(
                            "Upload",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Text(
                            if (connected) {
                                "${formatTraffic(uploadSpeed)}/s"
                            } else {
                                "0 B/s"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                Text(
                    "Total diterima: ${
                        if (statsAvailable) formatTraffic(receivedTotal)
                        else "—"
                    }",
                    style = MaterialTheme.typography.bodySmall
                )

                Text(
                    "Total dikirim: ${
                        if (statsAvailable) formatTraffic(sentTotal)
                        else "—"
                    }",
                    style = MaterialTheme.typography.bodySmall
                )

                val handshakeText = when {
                    !connected -> "Tidak terhubung"
                    handshake <= 0L -> "Belum ada handshake"
                    else -> {
                        val age = (
                            System.currentTimeMillis() - handshake
                        ).coerceAtLeast(0L) / 1000L

                        when {
                            age < 60L -> "$age detik yang lalu"
                            age < 3600L -> "${age / 60L} menit yang lalu"
                            else -> "${age / 3600L} jam yang lalu"
                        }
                    }
                }

                Text(
                    "Handshake terakhir: $handshakeText",
                    style = MaterialTheme.typography.bodySmall
                )

                if (connected && !statsAvailable) {
                    Text(
                        "Statistik belum tersedia.",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        VpnLatencyCard(
            connected = connected
        )
    }
}

private fun formatTraffic(bytes: Long): String {
    if (bytes < 1024L) {
        return "$bytes B"
    }

    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = -1

    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }

    return String.format(
        Locale.US,
        "%.2f %s",
        value,
        units[unitIndex]
    )
}
