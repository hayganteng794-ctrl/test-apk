package id.ngewed.free

import android.content.Context
import com.wireguard.android.backend.Backend
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.io.ByteArrayInputStream

class WireGuardController(context: Context) {

    private val backend: Backend =
        GoBackend(context.applicationContext)

    private var activeConfig: Config? = null

    @Volatile
    var state: Tunnel.State = Tunnel.State.DOWN
        private set

    private val tunnel = object : Tunnel {

        override fun getName(): String {
            return "ngewed-free"
        }

        override fun onStateChange(newState: Tunnel.State) {
            state = newState
        }
    }

    @Synchronized
    fun loadConfig(text: String) {
        check(currentState() != Tunnel.State.UP) {
            "Putuskan VPN sebelum mengganti konfigurasi."
        }

        require(text.isNotBlank()) {
            "Konfigurasi WireGuard kosong."
        }

        val parsedConfig = try {
            Config.parse(
                ByteArrayInputStream(
                    text.toByteArray(Charsets.UTF_8)
                )
            )
        } catch (e: Exception) {
            throw IllegalArgumentException(
                "Konfigurasi WireGuard tidak valid: ${e.message}",
                e
            )
        }

        activeConfig = parsedConfig
    }

    @Synchronized
    fun connect() {
        val config = activeConfig
            ?: throw IllegalStateException(
                "Pilih konfigurasi VPN terlebih dahulu."
            )

        try {
            backend.setState(
                tunnel,
                Tunnel.State.UP,
                config
            )

            state = backend.getState(tunnel)

            check(state == Tunnel.State.UP) {
                "VPN gagal masuk ke status UP."
            }

        } catch (e: Exception) {
            state = try {
                backend.getState(tunnel)
            } catch (_: Exception) {
                Tunnel.State.DOWN
            }

            throw e
        }
    }

    @Synchronized
    fun disconnect() {
        try {
            backend.setState(
                tunnel,
                Tunnel.State.DOWN,
                null
            )

            state = backend.getState(tunnel)

        } catch (e: Exception) {
            state = try {
                backend.getState(tunnel)
            } catch (_: Exception) {
                Tunnel.State.DOWN
            }

            throw e
        }
    }

    @Synchronized
    fun currentState(): Tunnel.State {
        state = backend.getState(tunnel)
        return state
    }

    fun isConnected(): Boolean {
        return currentState() == Tunnel.State.UP
    }
}
