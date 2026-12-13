package dev.dotp.rx.core.common

/**
 * Commands triggered by desktop keyboard shortcuts.
 */
enum class DesktopShortcutCommand {
    FOCUS_SEARCH,
    NEW_ITEM,
    REFRESH,
    BACK,
    CONFIRM_DIALOG,
}

enum class ShortcutKey {
    F,
    N,
    F5,
    ESCAPE,
    ENTER,
    OTHER,
}

data class KeyStroke(
    val key: ShortcutKey,
    val ctrl: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false,
    val meta: Boolean = false,
)

/**
 * Pure keyboard shortcut mapping for the pharmacy desktop shell:
 * - Ctrl+F -> [DesktopShortcutCommand.FOCUS_SEARCH]
 * - Ctrl+N -> [DesktopShortcutCommand.NEW_ITEM]
 * - F5 -> [DesktopShortcutCommand.REFRESH]
 * - Esc -> [DesktopShortcutCommand.BACK]
 * - Ctrl+Enter -> [DesktopShortcutCommand.CONFIRM_DIALOG]
 */
object ShortcutMap {

    fun resolve(stroke: KeyStroke): DesktopShortcutCommand? {
        if (stroke.alt || stroke.meta || stroke.shift) return null
        return when {
            stroke.ctrl && stroke.key == ShortcutKey.F -> DesktopShortcutCommand.FOCUS_SEARCH
            stroke.ctrl && stroke.key == ShortcutKey.N -> DesktopShortcutCommand.NEW_ITEM
            !stroke.ctrl && stroke.key == ShortcutKey.F5 -> DesktopShortcutCommand.REFRESH
            !stroke.ctrl && stroke.key == ShortcutKey.ESCAPE -> DesktopShortcutCommand.BACK
            stroke.ctrl && stroke.key == ShortcutKey.ENTER -> DesktopShortcutCommand.CONFIRM_DIALOG
            else -> null
        }
    }
}
