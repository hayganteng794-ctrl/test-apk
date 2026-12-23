
package id.ngewed.free

import android.app.Application
import com.wireguard.android.backend.GoBackend

class NgewedApplication : Application() {

    lateinit var wireGuardController: WireGuardController
        private set

    lateinit var multiVpnStore: MultiVpnConfigStore
        private set

    lateinit var vpnManagerStore: VpnManagerStore
        private set

    lateinit var autoReconnectManager: VpnAutoReconnectManager
        private set

    override fun onCreate() {
        super.onCreate()

        wireGuardController = WireGuardController(this)
        multiVpnStore = MultiVpnConfigStore(this)
        vpnManagerStore = VpnManagerStore(this)

        autoReconnectManager = VpnAutoReconnectManager(
            context = this,
            controller = wireGuardController,
            profileProvider = {
                val selectedId =
                    vpnManagerStore.getSelectedProfileId()

                if (selectedId.isNullOrBlank()) {
                    null
                } else {
                    multiVpnStore.getProfiles()
                        .firstOrNull { it.id == selectedId }
                }
            }
        )

        GoBackend.setAlwaysOnCallback {
            autoReconnectManager.onAlwaysOnTriggered()
        }

        if (autoReconnectManager.isEnabled()) {
            runCatching {
                autoReconnectManager.start()
            }
        }
    }
}
