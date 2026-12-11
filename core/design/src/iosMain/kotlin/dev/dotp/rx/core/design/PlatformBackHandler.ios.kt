package dev.dotp.rx.core.design

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    // Predictive back gesture / edge-swipe wiring on iOS is deferred (tracked in IOS_TODO.md).
}
