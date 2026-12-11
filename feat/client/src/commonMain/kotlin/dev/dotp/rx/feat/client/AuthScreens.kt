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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dotp.rx.core.design.BannerTone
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
import dev.dotp.rx.feat.client.resources.signin_change_phone
import dev.dotp.rx.feat.client.resources.signin_debug_fill_demo
import dev.dotp.rx.feat.client.resources.signin_debug_otp_hint
import dev.dotp.rx.feat.client.resources.signin_error_invalid_otp
import dev.dotp.rx.feat.client.resources.signin_error_invalid_phone
import dev.dotp.rx.feat.client.resources.signin_otp_label
import dev.dotp.rx.feat.client.resources.signin_otp_placeholder
import dev.dotp.rx.feat.client.resources.signin_phone_label
import dev.dotp.rx.feat.client.resources.signin_phone_placeholder
import dev.dotp.rx.feat.client.resources.signin_resend_ready
import dev.dotp.rx.feat.client.resources.signin_resend_wait
import dev.dotp.rx.feat.client.resources.signin_send_otp
import dev.dotp.rx.feat.client.resources.signin_subtitle
import dev.dotp.rx.feat.client.resources.signin_title
import dev.dotp.rx.feat.client.resources.signin_verify_cta
import org.jetbrains.compose.resources.stringResource

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_1._sign_up/code.html
@Composable
fun SignInScreen(
    viewModel: SignInViewModel,
    debugTools: Boolean,
    onNavigateToConsent: () -> Unit,
    onNavigateToHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val language = LocalLocale.current.language

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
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

            if (debugTools) {
                InfoBanner(
                    message = stringResource(Res.string.signin_debug_otp_hint),
                    tone = BannerTone.INFO,
                    actionLabel = stringResource(Res.string.signin_debug_fill_demo),
                    onAction = viewModel::fillDemoCustomerPhone,
                )
            }

            if (state.error != null) {
                val errorText = when (state.error) {
                    SignInError.INVALID_PHONE -> stringResource(Res.string.signin_error_invalid_phone)
                    SignInError.INVALID_OTP -> stringResource(Res.string.signin_error_invalid_otp)
                    SignInError.BACKEND_ERROR -> state.errorDetail.orEmpty()
                    null -> ""
                }
                if (errorText.isNotEmpty()) {
                    InfoBanner(message = errorText, tone = BannerTone.ERROR)
                }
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
