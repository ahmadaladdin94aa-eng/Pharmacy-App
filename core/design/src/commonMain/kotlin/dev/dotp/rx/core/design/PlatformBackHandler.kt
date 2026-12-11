package dev.dotp.rx.core.design

import androidx.compose.runtime.Composable

/**
 * Intercepts system back presses in common Compose code when [enabled] is true.
 *
 * API check (Compose Multiplatform 1.13.0): `org.jetbrains.compose.ui:ui-backhandler`
 * (`androidx.compose.ui.backhandler.BackHandler`) was deprecated in Compose Multiplatform 1.10.0+
 * through 1.13.0 in favor of `org.jetbrains.androidx.navigationevent:navigationevent-compose`
 * (`NavigationBackHandler`), neither of which is in `gradle/libs.versions.toml`. To avoid adding
 * new dependencies, this `expect/actual` delegates to `androidx.activity.compose.BackHandler` on
 * Android and no-ops on JVM desktop and iOS (recorded in `IOS_TODO.md`).
 */
@Composable
expect fun PlatformBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit,
)
