
package id.ngewed.free

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class VpnLatencyResult(
    val best: Long,
    val average: Long,
    val worst: Long
)

object VpnLatencyTester {

    private const val TEST_URL =
        "https://www.google.com/generate_204"

    fun measure(): VpnLatencyResult {
        val results = mutableListOf<Long>()

        repeat(3) {
            val connection = URL(TEST_URL)
                .openConnection() as HttpURLConnection

            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.useCaches = false
                connection.instanceFollowRedirects = true
                connection.setRequestProperty(
                    "Cache-Control",
                    "no-cache"
                )
                connection.setRequestProperty(
                    "Connection",
                    "close"
                )

                val start = SystemClock.elapsedRealtime()

                connection.connect()
                val responseCode = connection.responseCode

                val elapsed =
                    SystemClock.elapsedRealtime() - start

                require(responseCode in 200..399) {
                    "Server pengujian memberikan HTTP $responseCode."
                }

                results.add(elapsed.coerceAtLeast(1L))

            } finally {
                connection.disconnect()
            }
        }

        require(results.size == 3) {
            "Pengujian latency tidak lengkap."
        }

        return VpnLatencyResult(
            best = results.minOrNull() ?: 0L,
            average = results.average().toLong(),
            worst = results.maxOrNull() ?: 0L
        )
    }
}

@Composable
fun VpnLatencyCard(
    connected: Boolean,
    modifier: Modifier = Modifier
) {
    var testing by remember {
        mutableStateOf(false)
    }

    var result by remember {
        mutableStateOf<VpnLatencyResult?>(null)
    }

    var error by remember {
        mutableStateOf("")
    }

    val scope = rememberCoroutineScope()

    Card(
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "HTTPS Latency Test",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                if (connected) {
                    "Tes respons melalui koneksi VPN."
                } else {
                    "Hubungkan VPN sebelum melakukan tes."
                },
                style = MaterialTheme.typography.bodySmall
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LatencyValue(
                    label = "BEST",
                    value = result?.best
                )

                LatencyValue(
                    label = "AVERAGE",
                    value = result?.average
                )

                LatencyValue(
                    label = "WORST",
                    value = result?.worst
                )
            }

            Button(
                enabled = connected && !testing,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    testing = true
                    error = ""

                    scope.launch {
                        try {
                            result = withContext(Dispatchers.IO) {
                                VpnLatencyTester.measure()
                            }
                        } catch (e: Exception) {
                            error = e.message
                                ?: "Pengujian latency gagal."
                        } finally {
                            testing = false
                        }
                    }
                }
            ) {
                Text(
                    if (testing) {
                        "Mengukur..."
                    } else {
                        "Mulai Tes Latency"
                    }
                )
            }

            if (testing) {
                Text(
                    "Mengukur 3 koneksi HTTPS...",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (error.isNotBlank()) {
                Text(
                    error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Text(
                "Satuan: milidetik (ms). Hasil mencakup waktu koneksi HTTPS, termasuk jaringan dan TLS.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LatencyValue(
    label: String,
    value: Long?
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall
        )

        Text(
            value?.let { "$it ms" } ?: "--",
            style = MaterialTheme.typography.titleMedium
        )
    }
}
