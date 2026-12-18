package dev.dotp.rx

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.dotp.rx.core.common.DesktopFilePicker
import dev.dotp.rx.core.common.DesktopShortcutCommand
import dev.dotp.rx.core.common.FileKeyValueStore
import dev.dotp.rx.core.common.KeyStroke
import dev.dotp.rx.core.common.ShortcutKey
import dev.dotp.rx.core.common.ShortcutMap
import dev.dotp.rx.core.common.UserSettings
import dev.dotp.rx.core.common.WindowGeometry
import dev.dotp.rx.core.data.supabase.DesktopSupabaseConfigLoader
import dev.dotp.rx.core.design.LocalShortcutEvents
import dev.dotp.rx.core.design.OliveMossTheme
import dev.dotp.rx.core.design.rememberIsDarkTheme
import dev.dotp.rx.core.design.toAppFontChoice
import dev.dotp.rx.feat.pharm.DesktopAlertPlayer
import dev.dotp.rx.feat.pharm.FakePharmContainer
import dev.dotp.rx.feat.pharm.PharmApp
import dev.dotp.rx.feat.pharm.SupabasePharmContainer
import dev.dotp.rx.feat.pharm.pharmDesktopWindowTitle
import java.awt.Dimension
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.runBlocking

private fun currentWindowGeometry(windowState: WindowState): WindowGeometry {
    val absPos = windowState.position as? WindowPosition.Absolute
    return WindowGeometry(
        widthDp = windowState.size.width.value.toInt(),
        heightDp = windowState.size.height.value.toInt(),
        xDp = absPos?.x?.value?.toInt(),
        yDp = absPos?.y?.value?.toInt(),
    )
}

private fun mapComposeKeyEvent(event: KeyEvent): DesktopShortcutCommand? {
    if (event.type != KeyEventType.KeyDown) return null
    val mappedKey = when (event.key) {
        Key.F -> ShortcutKey.F
        Key.N -> ShortcutKey.N
        Key.F5 -> ShortcutKey.F5
        Key.Escape -> ShortcutKey.ESCAPE
        Key.Enter, Key.NumPadEnter -> ShortcutKey.ENTER
        else -> ShortcutKey.OTHER
    }
    return ShortcutMap.resolve(
        KeyStroke(
            key = mappedKey,
            ctrl = event.isCtrlPressed,
            shift = event.isShiftPressed,
            alt = event.isAltPressed,
            meta = event.isMetaPressed,
        ),
    )
}

@OptIn(FlowPreview::class)
fun main() {
    val isDebug = System.getProperty("rx.debug")?.toBooleanStrictOrNull() ?: false
    val keyValueStore = FileKeyValueStore()
    val supabaseConfig = DesktopSupabaseConfigLoader.load()
    val initialGeometry = runBlocking {
        WindowGeometry.parse(keyValueStore.getString(WindowGeometry.KEY_WINDOW_GEOMETRY))
    }

    application {
        val windowState = rememberWindowState(
            width = initialGeometry.widthDp.dp,
            height = initialGeometry.heightDp.dp,
            position = if (initialGeometry.xDp != null && initialGeometry.yDp != null) {
                WindowPosition(initialGeometry.xDp!!.dp, initialGeometry.yDp!!.dp)
            } else {
                WindowPosition.PlatformDefault
            },
        )
        val filePicker = remember { DesktopFilePicker() }
        val alertPlayer = remember { DesktopAlertPlayer() }
        val container = remember {
            if (supabaseConfig.isSupabaseConfigured) {
                SupabasePharmContainer(
                    config = supabaseConfig,
                    keyValueStore = keyValueStore,
                    filePicker = filePicker,
                    alertPlayer = alertPlayer,
                )
            } else {
                FakePharmContainer(
                    enableDebugSimulator = isDebug,
                    keyValueStore = keyValueStore,
                    filePicker = filePicker,
                    alertPlayer = alertPlayer,
                )
            }
        }
        val shortcutEvents = remember {
            MutableSharedFlow<DesktopShortcutCommand>(extraBufferCapacity = 16)
        }
        val windowTitle = pharmDesktopWindowTitle()

        Window(
            onCloseRequest = {
                val closingGeometry = currentWindowGeometry(windowState).clamped()
                runBlocking {
                    container.stopRealtime()
                    keyValueStore.putString(
                        WindowGeometry.KEY_WINDOW_GEOMETRY,
                        closingGeometry.serialize(),
                    )
                }
                alertPlayer.stopAlert()
                exitApplication()
            },
            title = windowTitle,
            state = windowState,
            onPreviewKeyEvent = { event ->
                val cmd = mapComposeKeyEvent(event)
                if (cmd != null && cmd != DesktopShortcutCommand.BACK) {
                    shortcutEvents.tryEmit(cmd)
                } else {
                    false
                }
            },
        ) {
            LaunchedEffect(window) {
                window.minimumSize = Dimension(
                    WindowGeometry.MIN_WIDTH_DP,
                    WindowGeometry.MIN_HEIGHT_DP,
                )
            }

            LaunchedEffect(windowState) {
                snapshotFlow { currentWindowGeometry(windowState).clamped() }
                    .distinctUntilChanged()
                    .debounce(350L)
                    .collect { geom ->
                        keyValueStore.putString(
                            WindowGeometry.KEY_WINDOW_GEOMETRY,
                            geom.serialize(),
                        )
                    }
            }

            val settings by container.userSettingsStore.settings.collectAsState(initial = UserSettings())
            CompositionLocalProvider(LocalShortcutEvents provides shortcutEvents) {
                OliveMossTheme(
                    darkTheme = rememberIsDarkTheme(settings.themeMode),
                    fontChoice = settings.fontPreference.toAppFontChoice(),
                ) {
                    PharmApp(
                        container = container,
                        debugTools = isDebug,
                    )
                }
            }
        }
    }
}
