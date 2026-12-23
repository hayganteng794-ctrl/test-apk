# NGEWED FREE 0.2.0 — WireGuard integration

This project embeds the official WireGuard for Android tunnel library (`com.wireguard.android:tunnel`) in the app. It imports a `.conf` using Android's document picker, requests Android VPN consent, and starts/stops the tunnel in-app. No separate WireGuard app is required once a config has been imported.

## Build

Open this folder in Android Studio (JDK 17) and build `app` > `assembleDebug`, or use the included GitHub Actions workflow after pushing this project to a GitHub repository.

## Important

- The app does not provide VPN servers. Import a valid config from a provider such as Proton VPN; free-plan server availability and limits are controlled by that provider.
- Do not hardcode or share private keys. The earlier config pasted into chat should be treated as exposed; revoke/regenerate it at the provider before reuse.
- This is a development build. It has not been compiled or tested on a device in this environment. Check connect/disconnect, DNS, IPv4/IPv6 routing, Android 16 behavior, and lifecycle before distributing.
- The current screen is a focused VPN integration build, not yet the complete visual/feature clone of the reference APK.
Build retry
