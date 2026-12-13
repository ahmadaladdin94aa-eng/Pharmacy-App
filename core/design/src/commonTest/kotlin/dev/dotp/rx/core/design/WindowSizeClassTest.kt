package dev.dotp.rx.core.design

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class WindowSizeClassTest {

    @Test
    fun computesWindowSizeClassAtExactBoundaries() {
        // COMPACT: < 600 dp
        assertEquals(WindowSizeClass.COMPACT, WindowSizeClass.compute(0f))
        assertEquals(WindowSizeClass.COMPACT, WindowSizeClass.compute(360f))
        assertEquals(WindowSizeClass.COMPACT, WindowSizeClass.compute(599f))
        assertEquals(WindowSizeClass.COMPACT, WindowSizeClass.compute(599.99f))
        assertEquals(WindowSizeClass.COMPACT, WindowSizeClass.compute(599.dp))

        // MEDIUM: 600..839 dp
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(600f))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(600))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(600.dp))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(600.01f))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(720f))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(839f))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(839.99f))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(839.dp))

        // EXPANDED: >= 840 dp
        assertEquals(WindowSizeClass.EXPANDED, WindowSizeClass.compute(840f))
        assertEquals(WindowSizeClass.EXPANDED, WindowSizeClass.compute(840))
        assertEquals(WindowSizeClass.EXPANDED, WindowSizeClass.compute(840.dp))
        assertEquals(WindowSizeClass.EXPANDED, WindowSizeClass.compute(840.01f))
        assertEquals(WindowSizeClass.EXPANDED, WindowSizeClass.compute(1200f))
        assertEquals(WindowSizeClass.EXPANDED, WindowSizeClass.compute(1920.dp))
    }
}
