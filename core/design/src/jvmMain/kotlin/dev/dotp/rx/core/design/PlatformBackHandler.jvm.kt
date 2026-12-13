package dev.dotp.rx.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import java.awt.GraphicsEnvironment
import java.awt.KeyEventPostProcessor
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    val currentOnBack by rememberUpdatedState(onBack)
    val isEnabled by rememberUpdatedState(enabled)

    DisposableEffect(Unit) {
        if (GraphicsEnvironment.isHeadless()) {
            return@DisposableEffect onDispose {}
        }
        val postProcessor = KeyEventPostProcessor { event ->
            if (
                isEnabled &&
                !event.isConsumed &&
                event.id == KeyEvent.KEY_PRESSED &&
                event.keyCode == KeyEvent.VK_ESCAPE &&
                !event.isControlDown &&
                !event.isAltDown &&
                !event.isMetaDown &&
                !event.isShiftDown
            ) {
                event.consume()
                currentOnBack()
                true
            } else {
                false
            }
        }
        val focusManager = runCatching { KeyboardFocusManager.getCurrentKeyboardFocusManager() }.getOrNull()
        focusManager?.addKeyEventPostProcessor(postProcessor)
        onDispose {
            focusManager?.removeKeyEventPostProcessor(postProcessor)
        }
    }
}
