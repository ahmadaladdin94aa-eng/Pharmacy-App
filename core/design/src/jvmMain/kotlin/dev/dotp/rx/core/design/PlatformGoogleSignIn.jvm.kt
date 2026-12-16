package dev.dotp.rx.core.design

import androidx.compose.runtime.Composable
import dev.dotp.rx.core.common.Outcome

@Composable
actual fun rememberGoogleSignInLauncher(
    webClientId: String,
    onResult: (Outcome<GoogleSignInToken?>) -> Unit,
): (() -> Unit)? = null
