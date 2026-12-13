package dev.dotp.rx.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WindowGeometryTest {

    @Test
    fun roundTripAndClampsMinimumSize() {
        val saved = WindowGeometry(widthDp = 1440, heightDp = 900, xDp = 120, yDp = 80)
        assertEquals(saved, WindowGeometry.parse(saved.serialize()))

        val tooSmall = WindowGeometry(widthDp = 400, heightDp = 300, xDp = 10, yDp = 20)
        val restored = WindowGeometry.parse(tooSmall.serialize())
        assertEquals(WindowGeometry.MIN_WIDTH_DP, restored.widthDp)
        assertEquals(WindowGeometry.MIN_HEIGHT_DP, restored.heightDp)
        assertEquals(10, restored.xDp)
        assertEquals(20, restored.yDp)
    }

    @Test
    fun invalidOrBlankReturnsDefaults() {
        val def = WindowGeometry.default()
        assertEquals(1200, def.widthDp)
        assertEquals(800, def.heightDp)
        assertNull(def.xDp)
        assertEquals(def, WindowGeometry.parse(null))
        assertEquals(def, WindowGeometry.parse("corrupt"))
        assertEquals(def, WindowGeometry.parse("abc,800"))
    }
}
