
package id.ngewed.free

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

data class VpnCountry(
    val code: String?,
    val name: String?
)

object VpnCountryDetector {

    fun detect(config: String): VpnCountry {
        return try {
            val endpoint = Regex(
                """(?im)^\s*Endpoint\s*=\s*(.+?)\s*$"""
            ).find(config)?.groupValues?.get(1)
                ?: return VpnCountry(null, null)

            val host = extractHost(endpoint)
                ?: return VpnCountry(null, null)

            val addresses = InetAddress.getAllByName(host)

            val publicAddress = addresses.firstOrNull {
                !it.isAnyLocalAddress &&
                !it.isLoopbackAddress &&
                !it.isLinkLocalAddress &&
                !it.isSiteLocalAddress &&
                !it.isMulticastAddress
            } ?: return VpnCountry(null, null)

            val ip = publicAddress.hostAddress
                ?: return VpnCountry(null, null)

            val connection = URL(
                "https://ipwho.is/$ip"
            ).openConnection() as HttpURLConnection

            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 7000
                connection.readTimeout = 7000
                connection.setRequestProperty(
                    "User-Agent",
                    "NGEWED-FREE-Android"
                )

                if (connection.responseCode != 200) {
                    return VpnCountry(null, null)
                }

                val response = connection.inputStream
                    .bufferedReader()
                    .use { it.readText() }

                val json = JSONObject(response)

                if (!json.optBoolean("success", false)) {
                    return VpnCountry(null, null)
                }

                val code = json.optString(
                    "country_code",
                    ""
                ).uppercase()

                val name = json.optString(
                    "country",
                    ""
                )

                if (!code.matches(Regex("[A-Z]{2}")) ||
                    name.isBlank()
                ) {
                    return VpnCountry(null, null)
                }

                VpnCountry(code, name)

            } finally {
                connection.disconnect()
            }

        } catch (e: Exception) {
            Log.w(
                "VpnCountryDetector",
                "Country detection failed",
                e
            )

            VpnCountry(null, null)
        }
    }

    private fun extractHost(endpoint: String): String? {
        val value = endpoint.trim()

        if (value.startsWith("[")) {
            val end = value.indexOf(']')
            if (end <= 1) return null
            return value.substring(1, end)
        }

        val colon = value.lastIndexOf(':')
        if (colon <= 0) return null

        val host = value.substring(0, colon).trim()

        return host.takeIf {
            it.isNotBlank() &&
            !it.contains(" ") &&
            !it.contains("/")
        }
    }
}
