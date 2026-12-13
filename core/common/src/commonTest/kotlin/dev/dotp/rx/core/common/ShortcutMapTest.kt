package dev.dotp.rx.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShortcutMapTest {

    @Test
    fun mapsAllSpecifiedDesktopShortcuts() {
        assertEquals(
            DesktopShortcutCommand.FOCUS_SEARCH,
            ShortcutMap.resolve(KeyStroke(ShortcutKey.F, ctrl = true)),
        )
        assertEquals(
            DesktopShortcutCommand.NEW_ITEM,
            ShortcutMap.resolve(KeyStroke(ShortcutKey.N, ctrl = true)),
        )
        assertEquals(
            DesktopShortcutCommand.REFRESH,
            ShortcutMap.resolve(KeyStroke(ShortcutKey.F5)),
        )
        assertEquals(
            DesktopShortcutCommand.BACK,
            ShortcutMap.resolve(KeyStroke(ShortcutKey.ESCAPE)),
        )
        assertEquals(
            DesktopShortcutCommand.CONFIRM_DIALOG,
            ShortcutMap.resolve(KeyStroke(ShortcutKey.ENTER, ctrl = true)),
        )
    }

    @Test
    fun rejectsUnmappedOrModifiedCombinations() {
        assertNull(ShortcutMap.resolve(KeyStroke(ShortcutKey.F, ctrl = false)))
        assertNull(ShortcutMap.resolve(KeyStroke(ShortcutKey.N, ctrl = false)))
        assertNull(ShortcutMap.resolve(KeyStroke(ShortcutKey.ENTER, ctrl = false)))
        assertNull(ShortcutMap.resolve(KeyStroke(ShortcutKey.F5, ctrl = true)))
        assertNull(ShortcutMap.resolve(KeyStroke(ShortcutKey.ESCAPE, ctrl = true)))
        assertNull(ShortcutMap.resolve(KeyStroke(ShortcutKey.F, ctrl = true, shift = true)))
        assertNull(ShortcutMap.resolve(KeyStroke(ShortcutKey.F, ctrl = true, alt = true)))
        assertNull(ShortcutMap.resolve(KeyStroke(ShortcutKey.OTHER, ctrl = true)))
    }
}
