
package id.ngewed.free

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import com.wireguard.android.backend.Tunnel
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class VpnAutoReconnectManager(
    context: Context,
    private val controller: WireGuardController,
    private val profileProvider: () -> VpnProfile?
) {

    companion object {
        private const val PREFS_NAME = "ngewed_auto_reconnect"
        private const val KEY_ENABLED = "enabled"

        private val RETRY_DELAYS = longArrayOf(
            2_000L,
            4_000L,
            8_000L,
            16_000L,
            30_000L
        )
    }

    private val appContext = context.applicationContext

    private val connectivityManager =
        appContext.getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

    private val preferences = appContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val handler = Handler(Looper.getMainLooper())

    private val executor = Executors.newSingleThreadScheduledExecutor()

    private val enabled = AtomicBoolean(false)
    private val connecting = AtomicBoolean(false)
    private val registered = AtomicBoolean(false)

    private var retryCount = 0

    private val callback = object :
        ConnectivityManager.NetworkCallback() {

        override fun onAvailable(network: Network) {
            if (!enabled.get()) return

            retryCount = 0
            scheduleReconnect(1_000L)
        }

        override fun onLost(network: Network) {
            // WireGuard menangani perpindahan jaringan sendiri.
            // Jangan memutus tunnel hanya karena jaringan berubah.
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

        if (!saved) {
            return false
        }

        enabled.set(value)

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

        if (!registered.compareAndSet(false, true)) {
            return
        }

        try {
            connectivityManager.registerDefaultNetworkCallback(
                callback
            )

            if (connectivityManager.activeNetwork != null) {
                scheduleReconnect(1_000L)
            }

        } catch (e: Exception) {
            registered.set(false)
            throw IllegalStateException(
                "Gagal mengaktifkan pemantauan jaringan: ${e.message}",
                e
            )
        }
    }

    @Synchronized
    fun stop() {
        enabled.set(false)

        handler.removeCallbacksAndMessages(null)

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

    private fun scheduleReconnect(delayMillis: Long) {
        if (!enabled.get()) return

        handler.postDelayed(
            {
                attemptReconnect()
            },
            delayMillis
        )
    }

    private fun attemptReconnect() {
        if (!enabled.get()) return

        if (!connecting.compareAndSet(false, true)) {
            return
        }

        executor.execute {
            try {
                if (!enabled.get()) return@execute

                if (controller.currentState() == Tunnel.State.UP) {
                    retryCount = 0
                    return@execute
                }

                val profile = profileProvider()
                    ?: return@execute

                controller.loadConfig(profile.config)
                controller.connect()

                if (controller.currentState() == Tunnel.State.UP) {
                    retryCount = 0
                    return@execute
                }

                scheduleNextRetry()

            } catch (_: Exception) {
                scheduleNextRetry()

            } finally {
                connecting.set(false)
            }
        }
    }

    private fun scheduleNextRetry() {
        if (!enabled.get()) return

        if (retryCount >= RETRY_DELAYS.size) {
            retryCount = 0
            return
        }

        val delay = RETRY_DELAYS[retryCount]
        retryCount++

        scheduleReconnect(delay)
    }
}
