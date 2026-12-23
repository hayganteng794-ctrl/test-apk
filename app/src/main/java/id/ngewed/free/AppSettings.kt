
package id.ngewed.free

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

private val LocalNgewedCompact = staticCompositionLocalOf { false }
private val LocalNgewedReduceAnimations = staticCompositionLocalOf { false }

object NgewedSettings {

    private const val PREFS_NAME = "ngewed_display_settings"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_COMPACT = "compact_mode"
    private const val KEY_REDUCE_ANIMATIONS = "reduce_animations"

    var themeMode by mutableStateOf("system")
        private set

    var compactMode by mutableStateOf(false)
        private set

    var reduceAnimations by mutableStateOf(false)
        private set

    private var initialized = false
    private var appContext: Context? = null

    fun initialize(context: Context) {
        if (initialized) return

        appContext = context.applicationContext

        val prefs = appContext!!.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        themeMode = prefs.getString(KEY_THEME, "system")
            ?.takeIf {
                it == "system" || it == "light" || it == "dark"
            } ?: "system"

        compactMode = prefs.getBoolean(KEY_COMPACT, false)
        reduceAnimations = prefs.getBoolean(
            KEY_REDUCE_ANIMATIONS,
            false
        )

        initialized = true
    }

    fun setTheme(mode: String): Boolean {
        if (mode !in listOf("system", "light", "dark")) {
            return false
        }

        val prefs = appContext?.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ) ?: return false

        if (!prefs.edit().putString(KEY_THEME, mode).commit()) {
            return false
        }

        themeMode = mode
        return true
    }

    fun setCompact(enabled: Boolean): Boolean {
        val prefs = appContext?.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ) ?: return false

        if (!prefs.edit().putBoolean(KEY_COMPACT, enabled).commit()) {
            return false
        }

        compactMode = enabled
        return true
    }

    fun setReduceAnimations(enabled: Boolean): Boolean {
        val prefs = appContext?.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ) ?: return false

        if (
            !prefs.edit()
                .putBoolean(KEY_REDUCE_ANIMATIONS, enabled)
                .commit()
        ) {
            return false
        }

        reduceAnimations = enabled
        return true
    }
}

@Composable
fun NgewedTheme(
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()

    val dark = when (NgewedSettings.themeMode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }

    CompositionLocalProvider(
        LocalNgewedCompact provides NgewedSettings.compactMode,
        LocalNgewedReduceAnimations provides NgewedSettings.reduceAnimations
    ) {
        MaterialTheme(
            colorScheme = if (dark) {
                darkColorScheme()
            } else {
                lightColorScheme()
            },
            content = content
        )
    }
}

@Composable
fun NgewedIsCompact(): Boolean {
    return LocalNgewedCompact.current
}

@Composable
fun NgewedShouldReduceAnimations(): Boolean {
    return LocalNgewedReduceAnimations.current
}

@Composable
fun NgewedSettingsPanel() {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Pengaturan Tampilan",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                "Tema aplikasi",
                style = MaterialTheme.typography.titleSmall
            )

            listOf(
                "system" to "Ikuti Sistem",
                "light" to "Light",
                "dark" to "Dark"
            ).forEach { (value, label) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = NgewedSettings.themeMode == value,
                        onClick = {
                            NgewedSettings.setTheme(value)
                        }
                    )

                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Compact Mode",
                        style = MaterialTheme.typography.titleSmall
                    )

                    Text(
                        "Tampilan lebih ringkas dan hemat ruang.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Switch(
                    checked = NgewedSettings.compactMode,
                    onCheckedChange = {
                        NgewedSettings.setCompact(it)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Reduce Animations",
                        style = MaterialTheme.typography.titleSmall
                    )

                    Text(
                        "Kurangi animasi perpindahan halaman.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Switch(
                    checked = NgewedSettings.reduceAnimations,
                    onCheckedChange = {
                        NgewedSettings.setReduceAnimations(it)
                    }
                )
            }
        }
    }
}
