package dev.dotp.rx.core.design

import androidx.compose.ui.platform.ClipEntry

/**
 * Creates a platform [ClipEntry] containing plain UTF-8 [text] for [androidx.compose.ui.platform.Clipboard.setClipEntry].
 *
 * `LocalClipboard` + `setClipEntry` replaces the deprecated `LocalClipboardManager`, while
 * `ClipEntry` construction remains platform-specific in Compose Multiplatform 1.13.0.
 */
expect fun plainTextClipEntry(text: String): ClipEntry
