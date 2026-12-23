
package id.ngewed.free

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import com.wireguard.android.backend.Tunnel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class VpnAutoReconnectManager(
    context: Context,
    private val controller: WireGuardController,
    private val profileProvider: () -> VpnProfile?
) {
    companion object {
        private const val PREFS_NAME = "ngewed_auto_reconnect"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_USER_DISCONNECTED = "user_disconnected"
        private const val KEY_CONNECTION_WANTED = "connection_wanted"

        private const val MONITOR_INTERVAL = 15_000L

        private val RETRY_DELAYS = longArrayOf(
            2_000L,
            4_000L,
            8_000L,
            16_000L,
            30_000L,
            60_000L
        )
    }

    private val appContext = context.applicationContext

    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
                as ConnectivityManager

    private val preferences = appContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val enabled = AtomicBoolean(false)
    private val connecting = AtomicBoolean(false)
    private val registered = AtomicBoolean(false)
    private val retryCount = AtomicInteger(0)

    private val userDisconnected = AtomicBoolean(
        preferences.getBoolean(KEY_USER_DISCONNECTED, false)
    )

    private val connectionWanted = AtomicBoolean(
        preferences.getBoolean(KEY_CONNECTION_WANTED, false)
    )

    private val reconnectRunnable = Runnable {
        attemptReconnect()
    }

    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (!enabled.get()) return

            if (
                connectionWanted.get() &&
                !userDisconnected.get()
            ) {
                attemptReconnect()
            }

            handler.postDelayed(this, MONITOR_INTERVAL)
        }
    }

    private val callback = object :
        ConnectivityManager.NetworkCallback() {

        override fun onAvailable(network: Network) {
            if (
                !enabled.get() ||
                !connectionWanted.get() ||
                userDisconnected.get()
            ) {
                return
            }

            retryCount.set(0)
            scheduleReconnect(1_000L)
        }

        override fun onLost(network: Network) {
            // WireGuard menangani perpindahan jaringan sendiri.
        }
    }

    fun isEnabled(): Boolean {
        return preferences.getBoolean(KEY_ENABLED, false)
    }

    @Synchronized
    fun setEnabled(value: Boolean): Boolean {
        val saved = preferences.edit()
            .putBoolean(KEY_ENABLED, value)
            .commit()

        if (!saved) return false

        if (value) {
            start()
        } else {
            stop()
        }

        return true
    }

    @Synchronized
    fun start() {
        if (!isEnabled()) {
            enabled.set(false)
            return
        }

        enabled.set(true)

        if (registered.compareAndSet(false, true)) {
            try {
                connectivityManager.registerDefaultNetworkCallback(
                    callback
                )
            } catch (e: Exception) {
                registered.set(false)
                enabled.set(false)

                throw IllegalStateException(
                    "Gagal memantau jaringan: ${e.message}",
                    e
                )
            }
        }

        handler.removeCallbacks(monitorRunnable)
        handler.postDelayed(
            monitorRunnable,
            MONITOR_INTERVAL
        )

        if (
            connectionWanted.get() &&
            !userDisconnected.get() &&
            connectivityManager.activeNetwork != null
        ) {
            scheduleReconnect(1_000L)
        }
    }

    @Synchronized
    fun stop() {
        enabled.set(false)

        handler.removeCallbacks(reconnectRunnable)
        handler.removeCallbacks(monitorRunnable)

        if (registered.compareAndSet(true, false)) {
            try {
                connectivityManager.unregisterNetworkCallback(
                    callback
                )
            } catch (_: Exception) {
                // Callback mungkin sudah dilepas sistem.
            }
        }
    }

    /**
     * Dipanggil ketika pengguna menekan Connect.
     * Belum mengaktifkan retry sampai koneksi berhasil.
     */
    fun onUserRequestedConnect() {
        userDisconnected.set(false)

        preferences.edit()
            .putBoolean(KEY_USER_DISCONNECTED, false)
            .apply()

        retryCount.set(0)
    }

    /**
     * Panggil hanya setelah WireGuard berhasil masuk status UP.
     */
    fun onConnectionEstablished() {
        userDisconnected.set(false)
        connectionWanted.set(true)

        preferences.edit()
            .putBoolean(KEY_USER_DISCONNECTED, false)
            .putBoolean(KEY_CONNECTION_WANTED, true)
            .apply()

        retryCount.set(0)
    }

    /**
     * Dipanggil ketika pengguna menekan Disconnect.
     */
    fun onUserDisconnected() {
        userDisconnected.set(true)
        connectionWanted.set(false)

        preferences.edit()
            .putBoolean(KEY_USER_DISCONNECTED, true)
            .putBoolean(KEY_CONNECTION_WANTED, false)
            .apply()

        handler.removeCallbacks(reconnectRunnable)
        retryCount.set(0)
    }

    /**
     * Dipanggil oleh callback Always-on milik WireGuard.
     */
    fun onAlwaysOnTriggered() {
        if (!isEnabled()) return

        userDisconnected.set(false)
        connectionWanted.set(true)

        preferences.edit()
            .putBoolean(KEY_USER_DISCONNECTED, false)
            .putBoolean(KEY_CONNECTION_WANTED, true)
            .apply()

        enabled.set(true)
        scheduleReconnect(1_000L)
    }

    private fun scheduleReconnect(delayMillis: Long) {
        if (
            !enabled.get() ||
            !connectionWanted.get() ||
            userDisconnected.get()
        ) {
            return
        }

        handler.removeCallbacks(reconnectRunnable)
        handler.postDelayed(
            reconnectRunnable,
            delayMillis
        )
    }

    private fun attemptReconnect() {
        if (
            !enabled.get() ||
            !connectionWanted.get() ||
            userDisconnected.get()
        ) {
            return
        }

        if (!connecting.compareAndSet(false, true)) return

        try {
            executor.execute {
                try {
                    if (
                        !enabled.get() ||
                        !connectionWanted.get() ||
                        userDisconnected.get()
                    ) {
                        return@execute
                    }

                    if (
                        controller.currentState() == Tunnel.State.UP
                    ) {
                        retryCount.set(0)
                        return@execute
                    }

                    val profile = profileProvider()

                    if (profile == null) {
                        scheduleNextRetry()
                        return@execute
                    }

                    controller.loadConfig(profile.config)
                    controller.connect()

                    if (
                        controller.currentState() == Tunnel.State.UP
                    ) {
                        retryCount.set(0)
                    } else {
                        scheduleNextRetry()
                    }

                } catch (_: Exception) {
                    scheduleNextRetry()
                } finally {
                    connecting.set(false)
                }
            }
        } catch (_: Exception) {
            connecting.set(false)
            scheduleNextRetry()
        }
    }

    private fun scheduleNextRetry() {
        if (
            !enabled.get() ||
            !connectionWanted.get() ||
            userDisconnected.get()
        ) {
            return
        }

        val index = retryCount.getAndUpdate {
            (it + 1).coerceAtMost(RETRY_DELAYS.size - 1)
        }.coerceIn(0, RETRY_DELAYS.size - 1)

        scheduleReconnect(RETRY_DELAYS[index])
    }
}
