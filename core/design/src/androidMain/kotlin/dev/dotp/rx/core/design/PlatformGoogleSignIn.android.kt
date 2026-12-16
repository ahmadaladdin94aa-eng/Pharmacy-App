package dev.dotp.rx.core.design

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.Sha256
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.Base64

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun generateRawNonce(): String {
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

@Composable
actual fun rememberGoogleSignInLauncher(
    webClientId: String,
    onResult: (Outcome<GoogleSignInToken?>) -> Unit,
): (() -> Unit)? {
    val cleanClientId = webClientId.trim()
    if (cleanClientId.isEmpty()) return null

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    return remember(cleanClientId, context, credentialManager) {
        {
            scope.launch {
                val activity = context.findActivity()
                if (activity == null) {
                    onResult(Outcome.Failure(AppError.Unexpected("No Activity context available for Google Sign-In")))
                    return@launch
                }
                val rawNonce = generateRawNonce()
                val hashedNonce = Sha256.hex(rawNonce)
                val option = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(cleanClientId)
                    .setAutoSelectEnabled(false)
                    .setNonce(hashedNonce)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(option)
                    .build()
                try {
                    val response = credentialManager.getCredential(
                        request = request,
                        context = activity,
                    )
                    val credential = response.credential
                    if (credential is CustomCredential &&
                        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                    ) {
                        val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                        onResult(
                            Outcome.Success(
                                GoogleSignInToken(
                                    idToken = googleCred.idToken,
                                    rawNonce = rawNonce,
                                ),
                            ),
                        )
                    } else {
                        onResult(Outcome.Failure(AppError.Unauthorized("Unsupported credential type")))
                    }
                } catch (_: GetCredentialCancellationException) {
                    onResult(Outcome.Success(null))
                } catch (t: Throwable) {
                    onResult(Outcome.Failure(AppError.Unauthorized(t.message ?: "Google Sign-In failed")))
                }
            }
        }
    }
}
