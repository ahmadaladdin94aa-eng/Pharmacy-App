package dev.dotp.rx.core.common

import kotlin.math.roundToInt

/**
 * Pure desktop window geometry model persisted through [KeyValueStore].
 */
data class WindowGeometry(
    val widthDp: Int = DEFAULT_WIDTH_DP,
    val heightDp: Int = DEFAULT_HEIGHT_DP,
    val xDp: Int? = null,
    val yDp: Int? = null,
) {
    fun clamped(): WindowGeometry = copy(
        widthDp = widthDp.coerceAtLeast(MIN_WIDTH_DP),
        heightDp = heightDp.coerceAtLeast(MIN_HEIGHT_DP),
    )

    fun serialize(): String = listOf(
        widthDp.toString(),
        heightDp.toString(),
        xDp?.toString().orEmpty(),
        yDp?.toString().orEmpty(),
    ).joinToString(",")

    companion object {
        const val KEY_WINDOW_GEOMETRY: String = "desktop_window_geometry"
        const val DEFAULT_WIDTH_DP: Int = 1200
        const val DEFAULT_HEIGHT_DP: Int = 800
        const val MIN_WIDTH_DP: Int = 960
        const val MIN_HEIGHT_DP: Int = 640

        fun default(): WindowGeometry = WindowGeometry()

        fun parse(raw: String?): WindowGeometry {
            if (raw.isNullOrBlank()) return default()
            val parts = raw.split(",")
            if (parts.size < 2) return default()
            val w = parts[0].toDoubleOrNull()?.roundToInt() ?: return default()
            val h = parts[1].toDoubleOrNull()?.roundToInt() ?: return default()
            val x = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.toDoubleOrNull()?.roundToInt()
            val y = parts.getOrNull(3)?.takeIf { it.isNotBlank() }?.toDoubleOrNull()?.roundToInt()
            return WindowGeometry(widthDp = w, heightDp = h, xDp = x, yDp = y).clamped()
        }
    }
}
