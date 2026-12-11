package dev.dotp.rx.core.design

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    // Desktop window back shortcut is not wired in Phase 2A.
}
