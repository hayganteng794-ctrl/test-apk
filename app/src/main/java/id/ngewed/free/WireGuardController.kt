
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

    private val tunnel = object : Tunnel {
        override fun getName(): String = "ngewed-free"

        override fun onStateChange(newState: Tunnel.State) {
            state = newState
        }
    }

    @Volatile
    var state: Tunnel.State = Tunnel.State.DOWN
        private set

    fun loadConfig(text: String) {
        require(
            text.contains("[Interface]") &&
            text.contains("[Peer]")
        ) {
            "File bukan konfigurasi WireGuard yang valid."
        }

        activeConfig = Config.parse(
            ByteArrayInputStream(
                text.toByteArray(Charsets.UTF_8)
            )
        )
    }

    fun connect() {
        val config = activeConfig
            ?: error("Pilih konfigurasi VPN terlebih dahulu.")

        backend.setState(
            tunnel,
            Tunnel.State.UP,
            config
        )

        state = backend.getState(tunnel)
    }

    fun disconnect() {
        backend.setState(
            tunnel,
            Tunnel.State.DOWN,
            null
        )

        state = backend.getState(tunnel)
    }

    fun currentState(): Tunnel.State {
        state = backend.getState(tunnel)
        return state
    }

    fun isConnected(): Boolean {
        return currentState() == Tunnel.State.UP
    }
}
