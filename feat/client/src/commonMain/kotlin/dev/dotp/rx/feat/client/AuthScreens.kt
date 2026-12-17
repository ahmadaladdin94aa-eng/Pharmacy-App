package dev.dotp.rx.feat.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.ErrorState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.ProductPlaceholderArt
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.localizedAppError
import dev.dotp.rx.core.design.rememberGoogleSignInLauncher
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.ConsentType
import dev.dotp.rx.feat.client.resources.Res
import dev.dotp.rx.feat.client.resources.action_close
import dev.dotp.rx.feat.client.resources.consent_continue_cta
import dev.dotp.rx.feat.client.resources.consent_health_title
import dev.dotp.rx.feat.client.resources.consent_must_accept_all
import dev.dotp.rx.feat.client.resources.consent_policy_version
import dev.dotp.rx.feat.client.resources.consent_privacy_title
import dev.dotp.rx.feat.client.resources.consent_read_button
import dev.dotp.rx.feat.client.resources.consent_subtitle
import dev.dotp.rx.feat.client.resources.consent_terms_title
import dev.dotp.rx.feat.client.resources.consent_title
import dev.dotp.rx.feat.client.resources.onboarding_error_name
import dev.dotp.rx.feat.client.resources.onboarding_error_phone
import dev.dotp.rx.feat.client.resources.onboarding_name_label
import dev.dotp.rx.feat.client.resources.onboarding_name_placeholder
import dev.dotp.rx.feat.client.resources.onboarding_phone_label
import dev.dotp.rx.feat.client.resources.onboarding_save_cta
import dev.dotp.rx.feat.client.resources.onboarding_sign_out
import dev.dotp.rx.feat.client.resources.onboarding_subtitle
import dev.dotp.rx.feat.client.resources.onboarding_title
import dev.dotp.rx.feat.client.resources.signin_change_email
import dev.dotp.rx.feat.client.resources.signin_change_phone
import dev.dotp.rx.feat.client.resources.signin_continue_google
import dev.dotp.rx.feat.client.resources.signin_debug_email_hint
import dev.dotp.rx.feat.client.resources.signin_debug_fill_demo
import dev.dotp.rx.feat.client.resources.signin_debug_fill_email_demo
import dev.dotp.rx.feat.client.resources.signin_debug_otp_hint
import dev.dotp.rx.feat.client.resources.signin_email_label
import dev.dotp.rx.feat.client.resources.signin_email_placeholder
import dev.dotp.rx.feat.client.resources.signin_error_invalid_email
import dev.dotp.rx.feat.client.resources.signin_error_invalid_email_code
import dev.dotp.rx.feat.client.resources.signin_error_invalid_otp
import dev.dotp.rx.feat.client.resources.signin_error_invalid_phone
import dev.dotp.rx.feat.client.resources.signin_google_failed
import dev.dotp.rx.feat.client.resources.signin_or_divider
import dev.dotp.rx.feat.client.resources.signin_otp_label
import dev.dotp.rx.feat.client.resources.signin_otp_placeholder
import dev.dotp.rx.feat.client.resources.signin_phone_label
import dev.dotp.rx.feat.client.resources.signin_phone_placeholder
import dev.dotp.rx.feat.client.resources.signin_resend_ready
import dev.dotp.rx.feat.client.resources.signin_resend_wait
import dev.dotp.rx.feat.client.resources.signin_send_email_code
import dev.dotp.rx.feat.client.resources.signin_send_otp
import dev.dotp.rx.feat.client.resources.signin_subtitle
import dev.dotp.rx.feat.client.resources.signin_title
import dev.dotp.rx.feat.client.resources.signin_use_demo_phone
import dev.dotp.rx.feat.client.resources.signin_use_email_instead
import dev.dotp.rx.feat.client.resources.signin_verify_cta
import org.jetbrains.compose.resources.stringResource

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_1._sign_up/code.html
@Composable
fun SignInScreen(
    viewModel: SignInViewModel,
    debugTools: Boolean,
    backendMode: BackendMode,
    googleWebClientId: String,
    onNavigateToOnboarding: () -> Unit,
    onNavigateToConsent: () -> Unit,
    onNavigateToHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val language = LocalLocale.current.language
    var usePhoneFallback by remember(backendMode) { mutableStateOf(false) }
    val googleLauncher = rememberGoogleSignInLauncher(
        webClientId = googleWebClientId,
        onResult = viewModel::signInWithGoogle,
    )

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SignInEvent.NavigateToOnboarding -> onNavigateToOnboarding()
                SignInEvent.NavigateToConsent -> onNavigateToConsent()
                SignInEvent.NavigateToHome -> onNavigateToHome()
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            ProductPlaceholderArt(
                requiresPrescription = false,
                size = OliveSpacing.touchLarge,
            )

            Text(
                text = stringResource(Res.string.signin_title),
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Text(
                text = stringResource(Res.string.signin_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val activeAppError = state.appError
            if (activeAppError != null) {
                InfoBanner(
                    message = localizedAppError(activeAppError),
                    tone = BannerTone.ERROR,
                )
            } else if (state.error != null) {
                val errorText = when (state.error) {
                    SignInError.INVALID_EMAIL -> stringResource(Res.string.signin_error_invalid_email)
                    SignInError.INVALID_EMAIL_CODE -> stringResource(Res.string.signin_error_invalid_email_code)
                    SignInError.INVALID_PHONE -> stringResource(Res.string.signin_error_invalid_phone)
                    SignInError.INVALID_OTP -> stringResource(Res.string.signin_error_invalid_otp)
                    SignInError.GOOGLE_FAILED -> stringResource(Res.string.signin_google_failed)
                    SignInError.BACKEND_ERROR -> state.errorDetail.orEmpty()
                    null -> ""
                }
                if (errorText.isNotEmpty()) {
                    InfoBanner(message = errorText, tone = BannerTone.ERROR)
                }
            }

            if (!usePhoneFallback || backendMode != BackendMode.FAKE) {
                if (debugTools && backendMode == BackendMode.FAKE) {
                    InfoBanner(
                        message = stringResource(Res.string.signin_debug_email_hint),
                        tone = BannerTone.INFO,
                        actionLabel = stringResource(Res.string.signin_debug_fill_email_demo),
                        onAction = viewModel::fillDemoEmail,
                    )
                }

                OutlinedTextField(
                    value = state.emailInput,
                    onValueChange = viewModel::onEmailChanged,
                    enabled = !state.emailOtpSent && !state.isLoading,
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    label = { Text(stringResource(Res.string.signin_email_label)) },
                    placeholder = { Text(stringResource(Res.string.signin_email_placeholder)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { viewModel.sendEmailCode() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = OliveSpacing.touchLarge),
                )

                if (!state.emailOtpSent) {
                    PrimaryButton(
                        text = stringResource(Res.string.signin_send_email_code),
                        onClick = viewModel::sendEmailCode,
                        enabled = !state.isLoading,
                        loading = state.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = state.emailOtpInput,
                        onValueChange = viewModel::onEmailOtpChanged,
                        enabled = !state.isLoading,
                        singleLine = true,
                        shape = OliveShapeTokens.md,
                        textStyle = MaterialTheme.typography.headlineMedium.tabular(),
                        label = { Text(stringResource(Res.string.signin_otp_label)) },
                        placeholder = { Text(stringResource(Res.string.signin_otp_placeholder)) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { viewModel.verifyEmailCode() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = OliveSpacing.touchLarge),
                    )

                    PrimaryButton(
                        text = stringResource(Res.string.signin_verify_cta),
                        onClick = viewModel::verifyEmailCode,
                        enabled = state.canVerifyEmailCode,
                        loading = state.isLoading,
                        leadingIcon = OliveIcons.Check,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextAction(
                            text = if (state.emailResendCooldownSeconds == 0) {
                                stringResource(Res.string.signin_resend_ready)
                            } else {
                                val secText = formatDigitsForLocale(state.emailResendCooldownSeconds, language)
                                stringResource(Res.string.signin_resend_wait, secText)
                            },
                            onClick = viewModel::sendEmailCode,
                            enabled = state.emailResendCooldownSeconds == 0 && !state.isLoading,
                        )

                        TextAction(
                            text = stringResource(Res.string.signin_change_email),
                            onClick = viewModel::editEmail,
                            enabled = !state.isLoading,
                        )
                    }
                }

                if (googleLauncher != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        Text(
                            text = stringResource(Res.string.signin_or_divider),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                    }

                    SecondaryButton(
                        text = stringResource(Res.string.signin_continue_google),
                        onClick = googleLauncher,
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (backendMode == BackendMode.FAKE) {
                    TextAction(
                        text = stringResource(Res.string.signin_use_demo_phone),
                        onClick = { usePhoneFallback = true },
                        enabled = !state.isLoading,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            } else {
                if (debugTools) {
                    InfoBanner(
                        message = stringResource(Res.string.signin_debug_otp_hint),
                        tone = BannerTone.INFO,
                        actionLabel = stringResource(Res.string.signin_debug_fill_demo),
                        onAction = viewModel::fillDemoCustomerPhone,
                    )
                }

                OutlinedTextField(
                    value = state.phoneInput,
                    onValueChange = viewModel::onPhoneChanged,
                    enabled = !state.otpSent && !state.isLoading,
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                    label = { Text(stringResource(Res.string.signin_phone_label)) },
                    placeholder = { Text(stringResource(Res.string.signin_phone_placeholder)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { viewModel.requestOtp() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = OliveSpacing.touchLarge),
                )

                if (!state.otpSent) {
                    PrimaryButton(
                        text = stringResource(Res.string.signin_send_otp),
                        onClick = viewModel::requestOtp,
                        enabled = !state.isLoading,
                        loading = state.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = state.otpInput,
                        onValueChange = viewModel::onOtpChanged,
                        enabled = !state.isLoading,
                        singleLine = true,
                        shape = OliveShapeTokens.md,
                        textStyle = MaterialTheme.typography.headlineMedium.tabular(),
                        label = { Text(stringResource(Res.string.signin_otp_label)) },
                        placeholder = { Text(stringResource(Res.string.signin_otp_placeholder)) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { viewModel.verifyOtp() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = OliveSpacing.touchLarge),
                    )

                    PrimaryButton(
                        text = stringResource(Res.string.signin_verify_cta),
                        onClick = viewModel::verifyOtp,
                        enabled = state.canVerifyOtp,
                        loading = state.isLoading,
                        leadingIcon = OliveIcons.Check,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextAction(
                            text = if (state.resendCooldownSeconds == 0) {
                                stringResource(Res.string.signin_resend_ready)
                            } else {
                                val secText = formatDigitsForLocale(state.resendCooldownSeconds, language)
                                stringResource(Res.string.signin_resend_wait, secText)
                            },
                            onClick = viewModel::requestOtp,
                            enabled = state.resendCooldownSeconds == 0 && !state.isLoading,
                        )

                        TextAction(
                            text = stringResource(Res.string.signin_change_phone),
                            onClick = viewModel::editPhone,
                            enabled = !state.isLoading,
                        )
                    }
                }

                TextAction(
                    text = stringResource(Res.string.signin_use_email_instead),
                    onClick = { usePhoneFallback = false },
                    enabled = !state.isLoading,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

@Composable
fun CustomerOnboardingScreen(
    viewModel: CustomerOnboardingViewModel,
    onNavigateToConsent: () -> Unit,
    onNavigateToHome: () -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                CustomerOnboardingEvent.NavigateToConsent -> onNavigateToConsent()
                CustomerOnboardingEvent.NavigateToHome -> onNavigateToHome()
                CustomerOnboardingEvent.SignedOut -> onSignedOut()
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            OliveTopBar(title = stringResource(Res.string.onboarding_title))
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            Text(
                text = stringResource(Res.string.onboarding_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val loadError = state.profileLoadError
            if (loadError != null) {
                ErrorState(
                    message = localizedAppError(loadError),
                    onRetry = viewModel::loadExistingProfile,
                )
                TextAction(
                    text = stringResource(Res.string.onboarding_sign_out),
                    onClick = viewModel::signOut,
                    enabled = !state.isSubmitting,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                return@Column
            }

            val appError = state.appError
            if (appError != null) {
                InfoBanner(message = localizedAppError(appError), tone = BannerTone.ERROR)
            } else if (state.error != null) {
                val errText = when (state.error) {
                    CustomerOnboardingError.NAME_REQUIRED -> stringResource(Res.string.onboarding_error_name)
                    CustomerOnboardingError.INVALID_PHONE -> stringResource(Res.string.onboarding_error_phone)
                    CustomerOnboardingError.BACKEND_ERROR -> state.errorDetail.orEmpty()
                    null -> ""
                }
                if (errText.isNotEmpty()) {
                    InfoBanner(message = errText, tone = BannerTone.ERROR)
                }
            }

            OutlinedTextField(
                value = state.fullNameInput,
                onValueChange = viewModel::onFullNameChanged,
                enabled = !state.isSubmitting,
                singleLine = true,
                shape = OliveShapeTokens.md,
                textStyle = MaterialTheme.typography.bodyLarge,
                label = { Text(stringResource(Res.string.onboarding_name_label)) },
                placeholder = { Text(stringResource(Res.string.onboarding_name_placeholder)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = OliveSpacing.touchLarge),
            )

            OutlinedTextField(
                value = state.phoneInput,
                onValueChange = viewModel::onPhoneChanged,
                enabled = !state.isSubmitting,
                singleLine = true,
                shape = OliveShapeTokens.md,
                textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                label = { Text(stringResource(Res.string.onboarding_phone_label)) },
                placeholder = { Text(stringResource(Res.string.signin_phone_placeholder)) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { viewModel.saveProfile() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = OliveSpacing.touchLarge),
            )

            PrimaryButton(
                text = stringResource(Res.string.onboarding_save_cta),
                onClick = viewModel::saveProfile,
                enabled = !state.isSubmitting,
                loading = state.isSubmitting,
                leadingIcon = OliveIcons.Check,
                modifier = Modifier.fillMaxWidth(),
            )

            TextAction(
                text = stringResource(Res.string.onboarding_sign_out),
                onClick = viewModel::signOut,
                enabled = !state.isSubmitting,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_1._sign_up/code.html
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsentScreen(
    viewModel: ConsentViewModel,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val localeLanguage = LocalLocale.current.language
    val policyBodies = consentBodyMap()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                ConsentEvent.ConsentRecorded -> onCompleted()
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.consent_title),
                subtitle = stringResource(Res.string.consent_policy_version, state.policyVersion),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            Text(
                text = stringResource(Res.string.consent_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state.error != null) {
                val msg = when (state.error) {
                    ConsentError.MUST_ACCEPT_ALL -> stringResource(Res.string.consent_must_accept_all)
                    ConsentError.BACKEND_ERROR -> state.errorDetail.orEmpty()
                    null -> ""
                }
                if (msg.isNotEmpty()) {
                    InfoBanner(message = msg, tone = BannerTone.ERROR)
                }
            }

            ConsentRowCard(
                title = stringResource(Res.string.consent_terms_title),
                checked = state.termsAccepted,
                onCheckedChange = { viewModel.setAccepted(ConsentType.TERMS, it) },
                onReadClick = { viewModel.openPolicySheet(ConsentType.TERMS) },
            )

            ConsentRowCard(
                title = stringResource(Res.string.consent_privacy_title),
                checked = state.privacyAccepted,
                onCheckedChange = { viewModel.setAccepted(ConsentType.PRIVACY, it) },
                onReadClick = { viewModel.openPolicySheet(ConsentType.PRIVACY) },
            )

            ConsentRowCard(
                title = stringResource(Res.string.consent_health_title),
                checked = state.healthDataAccepted,
                onCheckedChange = { viewModel.setAccepted(ConsentType.HEALTH_DATA, it) },
                onReadClick = { viewModel.openPolicySheet(ConsentType.HEALTH_DATA) },
            )

            Spacer(modifier = Modifier.height(OliveSpacing.sm))

            PrimaryButton(
                text = stringResource(Res.string.consent_continue_cta),
                onClick = { viewModel.submitConsents(localeLanguage, policyBodies) },
                enabled = state.allAccepted && !state.isSubmitting,
                loading = state.isSubmitting,
                leadingIcon = OliveIcons.Check,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val activeType = state.readingType
    if (activeType != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closePolicySheet,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
            ) {
                Text(
                    text = consentTitleFor(activeType),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = policyBodies[activeType].orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SecondaryButton(
                    text = stringResource(Res.string.action_close),
                    onClick = viewModel::closePolicySheet,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(OliveSpacing.md))
            }
        }
    }
}

@Composable
private fun ConsentRowCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onReadClick: () -> Unit,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        shape = OliveShapeTokens.lg,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OliveSpacing.touchLarge),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OliveSpacing.sm, vertical = OliveSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextAction(
                text = stringResource(Res.string.consent_read_button),
                onClick = onReadClick,
            )
        }
    }
}
