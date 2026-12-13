package dev.dotp.rx.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import dev.dotp.rx.core.common.DesktopShortcutCommand
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Ambient stream of desktop keyboard shortcut commands (Ctrl+F, Ctrl+N, F5, Esc, Ctrl+Enter).
 * Emits nothing on platforms that do not supply a keyboard shortcut bus.
 */
val LocalShortcutEvents = compositionLocalOf<Flow<DesktopShortcutCommand>> { emptyFlow() }

/**
 * Subscribes to [command] emissions from [LocalShortcutEvents] while this composable is active.
 */
@Composable
fun OnShortcutCommand(
    command: DesktopShortcutCommand,
    enabled: Boolean = true,
    onTrigger: () -> Unit,
) {
    val events = LocalShortcutEvents.current
    LaunchedEffect(events, command, enabled) {
        if (!enabled) return@LaunchedEffect
        events.collect { incoming ->
            if (incoming == command) {
                onTrigger()
            }
        }
    }
}
