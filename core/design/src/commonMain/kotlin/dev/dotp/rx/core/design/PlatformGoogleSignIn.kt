package dev.dotp.rx.core.design

import androidx.compose.runtime.Composable
import dev.dotp.rx.core.common.Outcome

data class GoogleSignInToken(
    val idToken: String,
    val rawNonce: String,
)

/**
 * Platform Google Sign-In launcher.
 * Returns a non-null click trigger ONLY on platforms supporting native Credential Manager Google Sign-In
 * when [webClientId] is non-blank; returns `null` on Desktop/iOS or when unconfigured.
 */
@Composable
expect fun rememberGoogleSignInLauncher(
    webClientId: String,
    onResult: (Outcome<GoogleSignInToken?>) -> Unit,
): (() -> Unit)?
