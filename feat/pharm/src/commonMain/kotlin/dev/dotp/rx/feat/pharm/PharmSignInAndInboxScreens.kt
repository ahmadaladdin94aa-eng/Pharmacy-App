package dev.dotp.rx.feat.pharm

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.dotp.rx.core.common.DesktopShortcutCommand
import dev.dotp.rx.core.data.InboxTab
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.design.AdaptiveNavScaffold
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.CountdownBadge
import dev.dotp.rx.core.design.EmptyState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveChoiceChip
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.OnShortcutCommand
import dev.dotp.rx.core.design.OrderStatusChip
import dev.dotp.rx.core.design.PlatformVerticalScrollbar
import dev.dotp.rx.core.design.PriceText
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.WindowSizeClass
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.localizedAppError
import dev.dotp.rx.core.design.rememberGoogleSignInLauncher
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.feat.pharm.resources.Res
import dev.dotp.rx.feat.pharm.resources.action_cancel
import dev.dotp.rx.feat.pharm.resources.alert_accept_cta
import dev.dotp.rx.feat.pharm.resources.alert_est_value
import dev.dotp.rx.feat.pharm.resources.alert_incoming_badge
import dev.dotp.rx.feat.pharm.resources.alert_later_cta
import dev.dotp.rx.feat.pharm.resources.alert_mute_sound
import dev.dotp.rx.feat.pharm.resources.alert_no_rx_label
import dev.dotp.rx.feat.pharm.resources.alert_reject_cta
import dev.dotp.rx.feat.pharm.resources.alert_rx_attached_label
import dev.dotp.rx.feat.pharm.resources.alert_unmute_sound
import dev.dotp.rx.feat.pharm.resources.badge_rx_required
import dev.dotp.rx.feat.pharm.resources.customer_first_name_fallback
import dev.dotp.rx.feat.pharm.resources.expired_clock_label
import dev.dotp.rx.feat.pharm.resources.expires_in_min
import dev.dotp.rx.feat.pharm.resources.inbox_action_delivery
import dev.dotp.rx.feat.pharm.resources.inbox_action_dispatch
import dev.dotp.rx.feat.pharm.resources.inbox_action_review
import dev.dotp.rx.feat.pharm.resources.inbox_courier_scope_banner
import dev.dotp.rx.feat.pharm.resources.inbox_detail_empty_message
import dev.dotp.rx.feat.pharm.resources.inbox_detail_empty_title
import dev.dotp.rx.feat.pharm.resources.inbox_empty_courier_message
import dev.dotp.rx.feat.pharm.resources.inbox_empty_message
import dev.dotp.rx.feat.pharm.resources.inbox_empty_title
import dev.dotp.rx.feat.pharm.resources.inbox_new_badge
import dev.dotp.rx.feat.pharm.resources.inbox_realtime_offline_banner
import dev.dotp.rx.feat.pharm.resources.inbox_tab_delivery
import dev.dotp.rx.feat.pharm.resources.inbox_tab_done
import dev.dotp.rx.feat.pharm.resources.inbox_tab_in_progress
import dev.dotp.rx.feat.pharm.resources.inbox_tab_label
import dev.dotp.rx.feat.pharm.resources.inbox_tab_new
import dev.dotp.rx.feat.pharm.resources.inbox_title
import dev.dotp.rx.feat.pharm.resources.items_count_label
import dev.dotp.rx.feat.pharm.resources.review_reject_dialog_title
import dev.dotp.rx.feat.pharm.resources.review_reject_reason_label
import dev.dotp.rx.feat.pharm.resources.review_reject_reason_rx
import dev.dotp.rx.feat.pharm.resources.review_reject_reason_stock
import dev.dotp.rx.feat.pharm.resources.review_reject_reason_zone
import dev.dotp.rx.feat.pharm.resources.signin_change_email
import dev.dotp.rx.feat.pharm.resources.signin_change_phone
import dev.dotp.rx.feat.pharm.resources.signin_continue_google
import dev.dotp.rx.feat.pharm.resources.signin_debug_email_hint
import dev.dotp.rx.feat.pharm.resources.signin_debug_fill_assistant
import dev.dotp.rx.feat.pharm.resources.signin_debug_fill_assistant_email
import dev.dotp.rx.feat.pharm.resources.signin_debug_fill_courier
import dev.dotp.rx.feat.pharm.resources.signin_debug_fill_courier_email
import dev.dotp.rx.feat.pharm.resources.signin_debug_fill_owner
import dev.dotp.rx.feat.pharm.resources.signin_debug_fill_owner_email
import dev.dotp.rx.feat.pharm.resources.signin_debug_fill_pharmacist
import dev.dotp.rx.feat.pharm.resources.signin_debug_fill_pharmacist_email
import dev.dotp.rx.feat.pharm.resources.signin_debug_hint
import dev.dotp.rx.feat.pharm.resources.signin_email_label
import dev.dotp.rx.feat.pharm.resources.signin_email_placeholder
import dev.dotp.rx.feat.pharm.resources.signin_error_invalid_email
import dev.dotp.rx.feat.pharm.resources.signin_error_invalid_email_code
import dev.dotp.rx.feat.pharm.resources.signin_error_invalid_otp
import dev.dotp.rx.feat.pharm.resources.signin_error_invalid_phone
import dev.dotp.rx.feat.pharm.resources.signin_error_not_staff
import dev.dotp.rx.feat.pharm.resources.signin_otp_label
import dev.dotp.rx.feat.pharm.resources.signin_otp_placeholder
import dev.dotp.rx.feat.pharm.resources.signin_phone_label
import dev.dotp.rx.feat.pharm.resources.signin_phone_placeholder
import dev.dotp.rx.feat.pharm.resources.signin_resend_ready
import dev.dotp.rx.feat.pharm.resources.signin_resend_wait
import dev.dotp.rx.feat.pharm.resources.signin_send_email_code
import dev.dotp.rx.feat.pharm.resources.signin_send_otp
import dev.dotp.rx.feat.pharm.resources.signin_subtitle
import dev.dotp.rx.feat.pharm.resources.signin_title
import dev.dotp.rx.feat.pharm.resources.signin_use_demo_phone
import dev.dotp.rx.feat.pharm.resources.signin_use_email_instead
import dev.dotp.rx.feat.pharm.resources.signin_verify_cta
import dev.dotp.rx.feat.pharm.resources.unlinked_check_again_cta
import dev.dotp.rx.feat.pharm.resources.unlinked_message
import dev.dotp.rx.feat.pharm.resources.unlinked_not_linked_yet
import dev.dotp.rx.feat.pharm.resources.unlinked_sign_out_cta
import dev.dotp.rx.feat.pharm.resources.unlinked_signed_in_as
import dev.dotp.rx.feat.pharm.resources.unlinked_title
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.jetbrains.compose.resources.stringResource

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_pharmacist_1._orders/code.html
@Composable
fun PharmSignInScreen(
    viewModel: PharmSignInViewModel,
    debugTools: Boolean,
    backendMode: BackendMode,
    googleWebClientId: String,
    onSignedIn: () -> Unit,
    onSignedInUnlinked: () -> Unit,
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
                PharmSignInEvent.SignedIn -> onSignedIn()
                PharmSignInEvent.SignedInUnlinked -> onSignedInUnlinked()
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
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(OliveShapeTokens.lg)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = OliveIcons.Medication,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }

            Text(
                text = stringResource(Res.string.signin_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(Res.string.signin_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val appError = state.appError
            if (appError != null) {
                InfoBanner(
                    message = localizedAppError(appError),
                    tone = BannerTone.ERROR,
                )
            } else {
                val errMessage = when (state.error) {
                    PharmSignInError.INVALID_EMAIL -> stringResource(Res.string.signin_error_invalid_email)
                    PharmSignInError.INVALID_EMAIL_CODE -> stringResource(Res.string.signin_error_invalid_email_code)
                    PharmSignInError.INVALID_PHONE -> stringResource(Res.string.signin_error_invalid_phone)
                    PharmSignInError.INVALID_OTP -> stringResource(Res.string.signin_error_invalid_otp)
                    PharmSignInError.NOT_REGISTERED_STAFF -> stringResource(Res.string.signin_error_not_staff)
                    PharmSignInError.BACKEND_ERROR -> state.errorDetail
                    null -> null
                }
                if (!errMessage.isNullOrBlank()) {
                    InfoBanner(
                        message = errMessage,
                        tone = BannerTone.ERROR,
                    )
                }
            }

            if (!usePhoneFallback || backendMode != BackendMode.FAKE) {
                OutlinedTextField(
                    value = state.emailInput,
                    onValueChange = viewModel::onEmailChanged,
                    enabled = !state.emailOtpSent && !state.isLoading,
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.signin_email_label)) },
                    placeholder = { Text(stringResource(Res.string.signin_email_placeholder)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { viewModel.sendEmailCode() }),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!state.emailOtpSent) {
                    PrimaryButton(
                        text = stringResource(Res.string.signin_send_email_code),
                        onClick = viewModel::sendEmailCode,
                        enabled = state.canSendEmailCode,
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
                        label = { Text(stringResource(Res.string.signin_otp_label)) },
                        placeholder = { Text(stringResource(Res.string.signin_otp_placeholder)) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { viewModel.verifyEmailCode() }),
                        modifier = Modifier.fillMaxWidth(),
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
                    SecondaryButton(
                        text = stringResource(Res.string.signin_continue_google),
                        onClick = googleLauncher,
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (debugTools && backendMode == BackendMode.FAKE) {
                    Surface(
                        shape = OliveShapeTokens.lg,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(OliveSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                        ) {
                            Text(
                                text = stringResource(Res.string.signin_debug_email_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SecondaryButton(
                                text = stringResource(Res.string.signin_debug_fill_owner_email),
                                onClick = { viewModel.fillDemoEmail(PharmSignInViewModel.DEMO_OWNER_EMAIL) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            SecondaryButton(
                                text = stringResource(Res.string.signin_debug_fill_pharmacist_email),
                                onClick = { viewModel.fillDemoEmail(PharmSignInViewModel.DEMO_PHARMACIST_EMAIL) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            SecondaryButton(
                                text = stringResource(Res.string.signin_debug_fill_assistant_email),
                                onClick = { viewModel.fillDemoEmail(PharmSignInViewModel.DEMO_ASSISTANT_EMAIL) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            SecondaryButton(
                                text = stringResource(Res.string.signin_debug_fill_courier_email),
                                onClick = { viewModel.fillDemoEmail(PharmSignInViewModel.DEMO_COURIER_EMAIL) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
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
                OutlinedTextField(
                    value = state.phoneInput,
                    onValueChange = viewModel::onPhoneChanged,
                    enabled = !state.otpSent && !state.isLoading,
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.signin_phone_label)) },
                    placeholder = { Text(stringResource(Res.string.signin_phone_placeholder)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!state.otpSent) {
                    PrimaryButton(
                        text = stringResource(Res.string.signin_send_otp),
                        onClick = viewModel::requestOtp,
                        enabled = state.canRequestOtp,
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
                        label = { Text(stringResource(Res.string.signin_otp_label)) },
                        placeholder = { Text(stringResource(Res.string.signin_otp_placeholder)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PrimaryButton(
                        text = stringResource(Res.string.signin_verify_cta),
                        onClick = viewModel::verifyOtp,
                        enabled = state.canVerifyOtp,
                        loading = state.isLoading,
                        leadingIcon = OliveIcons.Check,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextAction(
                        text = stringResource(Res.string.signin_change_phone),
                        onClick = viewModel::editPhone,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (debugTools) {
                    Surface(
                        shape = OliveShapeTokens.lg,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(OliveSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                        ) {
                            Text(
                                text = stringResource(Res.string.signin_debug_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SecondaryButton(
                                text = stringResource(Res.string.signin_debug_fill_owner),
                                onClick = { viewModel.fillDemoPhone(PharmSignInViewModel.DEMO_OWNER_PHONE) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            SecondaryButton(
                                text = stringResource(Res.string.signin_debug_fill_pharmacist),
                                onClick = { viewModel.fillDemoPhone(PharmSignInViewModel.DEMO_PHARMACIST_PHONE) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            SecondaryButton(
                                text = stringResource(Res.string.signin_debug_fill_assistant),
                                onClick = { viewModel.fillDemoPhone(PharmSignInViewModel.DEMO_ASSISTANT_PHONE) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            SecondaryButton(
                                text = stringResource(Res.string.signin_debug_fill_courier),
                                onClick = { viewModel.fillDemoPhone(PharmSignInViewModel.DEMO_COURIER_PHONE) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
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
fun UnlinkedStaffGateScreen(
    viewModel: UnlinkedStaffViewModel,
    onLinked: () -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                UnlinkedStaffEvent.Linked -> onLinked()
                UnlinkedStaffEvent.SignedOut -> onSignedOut()
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            OliveTopBar(title = stringResource(Res.string.unlinked_title))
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
            if (state.email.isNotBlank()) {
                Text(
                    text = stringResource(Res.string.unlinked_signed_in_as, state.email),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = stringResource(Res.string.unlinked_message),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val appError = state.appError
            if (appError != null) {
                InfoBanner(message = localizedAppError(appError), tone = BannerTone.ERROR)
            } else if (!state.errorMessage.isNullOrBlank()) {
                InfoBanner(message = state.errorMessage.orEmpty(), tone = BannerTone.ERROR)
            } else if (state.notLinkedYet) {
                InfoBanner(
                    message = stringResource(Res.string.unlinked_not_linked_yet),
                    tone = BannerTone.WARNING,
                )
            }

            PrimaryButton(
                text = stringResource(Res.string.unlinked_check_again_cta),
                onClick = viewModel::checkAgain,
                enabled = !state.isChecking,
                loading = state.isChecking,
                modifier = Modifier.fillMaxWidth(),
            )

            SecondaryButton(
                text = stringResource(Res.string.unlinked_sign_out_cta),
                onClick = viewModel::signOut,
                enabled = !state.isChecking,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_pharmacist_1._orders/code.html
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OrdersInboxScreen(
    viewModel: OrdersInboxViewModel,
    newOrdersCount: Int,
    dispatchCount: Int,
    deliveryCount: Int,
    onOpenOrder: (InboxOrderRow) -> Unit,
    onNavigateTab: (PharmRoute) -> Unit,
    modifier: Modifier = Modifier,
    container: PharmContainer? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language
    val pharmacyTitle = if (isArabic) state.pharmacyNameAr else state.pharmacyNameEn
    val isCourier = state.role == StaffRole.COURIER
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current

    OnShortcutCommand(DesktopShortcutCommand.REFRESH) {
        viewModel.refresh()
    }

    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                viewModel.refresh()
                delay(20_000L)
            }
        }
    }

    AdaptiveNavScaffold(
        items = pharmNavItems(
            newOrdersCount = newOrdersCount,
            dispatchCount = dispatchCount,
            deliveryCount = deliveryCount,
            role = state.role,
        ),
        selectedKey = "inbox",
        onSelect = { key -> navigateToTabKey(key, onNavigateTab) },
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.inbox_title),
                subtitle = pharmacyTitle.takeIf { it.isNotBlank() },
                actions = {
                    val sentCount = state.tabCounts[InboxTab.NEW] ?: 0
                    if (sentCount > 0 && !isCourier) {
                        val badgeStr = formatDigitsForLocale(sentCount, language)
                        Surface(
                            shape = OliveShapeTokens.full,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = stringResource(Res.string.inbox_new_badge, badgeStr),
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(
                                    horizontal = OliveSpacing.sm,
                                    vertical = OliveSpacing.xs,
                                ),
                            )
                        }
                    }
                },
            )
        },
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
    ) { sizeClass ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (state.isLoading) {
                LoadingState(modifier = Modifier.fillMaxSize())
            } else {

        val visibleTabs = if (isCourier) {
            listOf(InboxTab.DELIVERY, InboxTab.DONE)
        } else {
            InboxTab.entries
        }

        if (sizeClass == WindowSizeClass.EXPANDED) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .width(380.dp)
                        .fillMaxHeight()
                        .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                ) {
                    if (isCourier) {
                        InfoBanner(
                            message = stringResource(Res.string.inbox_courier_scope_banner),
                            tone = BannerTone.INFO,
                        )
                    }
                    state.orderSyncError?.let { syncErr ->
                        InfoBanner(
                            message = localizedAppError(syncErr),
                            tone = BannerTone.ERROR,
                        )
                    }
                    if (state.isRealtimeOffline) {
                        InfoBanner(
                            message = stringResource(Res.string.inbox_realtime_offline_banner),
                            tone = BannerTone.WARNING,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    ) {
                        visibleTabs.forEach { tab ->
                            val tabName = when (tab) {
                                InboxTab.NEW -> stringResource(Res.string.inbox_tab_new)
                                InboxTab.IN_PROGRESS -> stringResource(Res.string.inbox_tab_in_progress)
                                InboxTab.DELIVERY -> stringResource(Res.string.inbox_tab_delivery)
                                InboxTab.DONE -> stringResource(Res.string.inbox_tab_done)
                            }
                            val countStr = formatDigitsForLocale(state.tabCounts[tab] ?: 0, language)
                            OliveChoiceChip(
                                label = stringResource(Res.string.inbox_tab_label, tabName, countStr),
                                selected = state.selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                            )
                        }
                    }

                    if (state.orders.isEmpty()) {
                        EmptyState(
                            title = stringResource(Res.string.inbox_empty_title),
                            message = if (isCourier) {
                                stringResource(Res.string.inbox_empty_courier_message)
                            } else {
                                stringResource(Res.string.inbox_empty_message)
                            },
                            icon = OliveIcons.Orders,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Box(modifier = Modifier.weight(1f)) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = OliveSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                            ) {
                                items(state.orders, key = { it.order.id }) { row ->
                                    InboxOrderCard(
                                        row = row,
                                        language = language,
                                        isSelected = row.order.id == state.selectedOrderId,
                                        onClick = { viewModel.selectOrder(row.order.id) },
                                    )
                                }
                            }
                            PlatformVerticalScrollbar(
                                listState = listState,
                                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    val currentSelectedId = state.selectedOrderId
                    if (currentSelectedId == null || container == null) {
                        EmptyState(
                            title = stringResource(Res.string.inbox_detail_empty_title),
                            message = stringResource(Res.string.inbox_detail_empty_message),
                            icon = OliveIcons.Orders,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        val selectedRow = state.orders.find { it.order.id == currentSelectedId }
                        val status = selectedRow?.order?.status
                        when (status) {
                            OrderStatus.PREPARING -> {
                                val dispatchVm = remember(currentSelectedId) {
                                    DispatchViewModel(currentSelectedId, container)
                                }
                                DispatchScreen(
                                    viewModel = dispatchVm,
                                    newOrdersCount = newOrdersCount,
                                    dispatchCount = dispatchCount,
                                    deliveryCount = deliveryCount,
                                    role = state.role,
                                    onBack = { viewModel.selectOrder(null) },
                                    onDispatched = { viewModel.selectOrder(null) },
                                    onNavigateTab = onNavigateTab,
                                    showNavigation = false,
                                )
                            }
                            OrderStatus.OUT_FOR_DELIVERY -> {
                                val deliveryVm = remember(currentSelectedId) {
                                    DeliveryPaymentViewModel(currentSelectedId, container)
                                }
                                DeliveryPaymentScreen(
                                    viewModel = deliveryVm,
                                    newOrdersCount = newOrdersCount,
                                    dispatchCount = dispatchCount,
                                    deliveryCount = deliveryCount,
                                    onBack = { viewModel.selectOrder(null) },
                                    onMarkedDelivered = { viewModel.selectOrder(null) },
                                    onNavigateTab = onNavigateTab,
                                    showNavigation = false,
                                )
                            }
                            else -> {
                                val reviewVm = remember(currentSelectedId) {
                                    OrderReviewViewModel(currentSelectedId, container)
                                }
                                OrderReviewScreen(
                                    viewModel = reviewVm,
                                    onBack = { viewModel.selectOrder(null) },
                                    onQuoteSent = { viewModel.selectOrder(null) },
                                    onOrderRejected = { viewModel.selectOrder(null) },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
            ) {
                if (isCourier) {
                    InfoBanner(
                        message = stringResource(Res.string.inbox_courier_scope_banner),
                        tone = BannerTone.INFO,
                    )
                }
                state.orderSyncError?.let { syncErr ->
                    InfoBanner(
                        message = localizedAppError(syncErr),
                        tone = BannerTone.ERROR,
                    )
                }
                if (state.isRealtimeOffline) {
                    InfoBanner(
                        message = stringResource(Res.string.inbox_realtime_offline_banner),
                        tone = BannerTone.WARNING,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    visibleTabs.forEach { tab ->
                        val tabName = when (tab) {
                            InboxTab.NEW -> stringResource(Res.string.inbox_tab_new)
                            InboxTab.IN_PROGRESS -> stringResource(Res.string.inbox_tab_in_progress)
                            InboxTab.DELIVERY -> stringResource(Res.string.inbox_tab_delivery)
                            InboxTab.DONE -> stringResource(Res.string.inbox_tab_done)
                        }
                        val countStr = formatDigitsForLocale(state.tabCounts[tab] ?: 0, language)
                        OliveChoiceChip(
                            label = stringResource(Res.string.inbox_tab_label, tabName, countStr),
                            selected = state.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                        )
                    }
                }

                if (state.orders.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        EmptyState(
                            title = stringResource(Res.string.inbox_empty_title),
                            message = if (isCourier) {
                                stringResource(Res.string.inbox_empty_courier_message)
                            } else {
                                stringResource(Res.string.inbox_empty_message)
                            },
                            icon = OliveIcons.Orders,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    Box(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = OliveSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                        ) {
                            items(state.orders, key = { it.order.id }) { row ->
                                InboxOrderCard(
                                    row = row,
                                    language = language,
                                    isSelected = row.order.id == state.selectedOrderId,
                                    onClick = {
                                        viewModel.selectOrder(row.order.id)
                                        onOpenOrder(row)
                                    },
                                )
                            }
                        }
                        PlatformVerticalScrollbar(
                            listState = listState,
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        )
                    }
                }
            }
        }
            }
        }
    }
}

@Composable
private fun InboxOrderCard(
    row: InboxOrderRow,
    language: String,
    isSelected: Boolean = false,
    onClick: () -> Unit,
) {
    val order = row.order
    val status = row.projection.status ?: order.status
    val itemCountStr = formatDigitsForLocale(row.itemCount, language)
    val customerFirstName = row.customerFirstName ?: stringResource(Res.string.customer_first_name_fallback)

    Surface(
        onClick = onClick,
        shape = OliveShapeTokens.lg,
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OliveSpacing.touchMin),
    ) {
        Column(
            modifier = Modifier.padding(OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = order.displayReference(),
                    style = MaterialTheme.typography.titleLarge.tabular(),
                )
                OrderStatusChip(status = status)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$customerFirstName • ${stringResource(Res.string.items_count_label, itemCountStr)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PriceText(
                    piastres = order.totalPiastres,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (order.hasPrescription) {
                        Surface(
                            shape = OliveShapeTokens.sm,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = stringResource(Res.string.badge_rx_required),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(
                                    horizontal = OliveSpacing.sm,
                                    vertical = OliveSpacing.xs,
                                ),
                            )
                        }
                    }
                    if (!status.isTerminal) {
                        if (row.isExpiredOnClock) {
                            CountdownBadge(
                                text = stringResource(Res.string.expired_clock_label),
                                tone = BannerTone.ERROR,
                            )
                        } else if (row.expiresInMinutes != null) {
                            val minStr = formatDigitsForLocale(row.expiresInMinutes.toInt(), language)
                            CountdownBadge(
                                text = stringResource(Res.string.expires_in_min, minStr),
                                tone = BannerTone.WARNING,
                            )
                        }
                    }
                }

                val actionText = when (status) {
                    OrderStatus.PREPARING -> stringResource(Res.string.inbox_action_dispatch)
                    OrderStatus.OUT_FOR_DELIVERY -> stringResource(Res.string.inbox_action_delivery)
                    else -> stringResource(Res.string.inbox_action_review)
                }
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_pharmacist_2._new_order_alert/code.html
@Composable
fun NewOrderAlertOverlay(
    state: NewOrderAlertUiState,
    onAccept: (String) -> Unit,
    onReject: (String, String?) -> Unit,
    onLater: (String) -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alert = state.activeAlert ?: return
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language
    var showRejectDialog by remember(alert.order.id) { mutableStateOf(false) }

    val pulse = rememberInfiniteTransition(label = "incoming_order_pulse")
    val borderColor by pulse.animateColor(
        initialValue = MaterialTheme.colorScheme.primary,
        targetValue = MaterialTheme.colorScheme.tertiary,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_border",
    )

    val customerFirstName = alert.customerFirstName ?: stringResource(Res.string.customer_first_name_fallback)
    val zoneName = if (isArabic) {
        alert.zoneNameAr ?: alert.zoneNameEn.orEmpty()
    } else {
        alert.zoneNameEn ?: alert.zoneNameAr.orEmpty()
    }
    val itemCountStr = formatDigitsForLocale(alert.itemCount, language)

    Surface(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f))
            .safeDrawingPadding(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(OliveSpacing.pageMargin),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            Spacer(modifier = Modifier.height(OliveSpacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = OliveShapeTokens.full,
                    color = borderColor,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = OliveIcons.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(Res.string.alert_incoming_badge),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }

                alert.expiresInMinutes?.let { mins ->
                    val minStr = formatDigitsForLocale(mins.toInt(), language)
                    CountdownBadge(
                        text = stringResource(Res.string.expires_in_min, minStr),
                        tone = BannerTone.WARNING,
                    )
                }
            }

            val alertError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
            if (!alertError.isNullOrBlank()) {
                InfoBanner(
                    message = alertError,
                    tone = BannerTone.ERROR,
                )
            }

            Surface(
                shape = OliveShapeTokens.xl,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(2.dp, borderColor),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(OliveSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = alert.order.displayReference(),
                            style = MaterialTheme.typography.displayMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = OliveIcons.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }

                    Text(
                        text = listOfNotNull(
                            customerFirstName,
                            zoneName.takeIf { it.isNotBlank() },
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    Text(
                        text = stringResource(Res.string.items_count_label, itemCountStr) + " • " +
                            if (alert.order.hasPrescription) {
                                stringResource(Res.string.alert_rx_attached_label)
                            } else {
                                stringResource(Res.string.alert_no_rx_label)
                            },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (alert.order.hasPrescription) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.alert_est_value),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PriceText(
                            piastres = alert.order.totalPiastres,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            PrimaryButton(
                text = stringResource(Res.string.alert_accept_cta),
                onClick = { onAccept(alert.order.id) },
                enabled = !state.isSubmitting,
                loading = state.isSubmitting,
                leadingIcon = OliveIcons.Check,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                SecondaryButton(
                    text = stringResource(Res.string.alert_later_cta),
                    onClick = { onLater(alert.order.id) },
                    enabled = !state.isSubmitting,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = stringResource(Res.string.alert_reject_cta),
                    onClick = { showRejectDialog = true },
                    enabled = !state.isSubmitting,
                    modifier = Modifier.weight(1f),
                )
            }

            TextAction(
                text = if (state.isMuted) {
                    stringResource(Res.string.alert_unmute_sound)
                } else {
                    stringResource(Res.string.alert_mute_sound)
                },
                onClick = onToggleMute,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showRejectDialog) {
        RejectOrderDialog(
            onConfirm = { reason ->
                showRejectDialog = false
                onReject(alert.order.id, reason)
            },
            onDismiss = { showRejectDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RejectOrderDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val presetReasons = listOf(
        stringResource(Res.string.review_reject_reason_stock),
        stringResource(Res.string.review_reject_reason_rx),
        stringResource(Res.string.review_reject_reason_zone),
    )
    var reason by remember { mutableStateOf(presetReasons.first()) }

    OnShortcutCommand(DesktopShortcutCommand.CONFIRM_DIALOG) {
        onConfirm(reason)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OliveShapeTokens.xl,
        title = {
            Text(
                text = stringResource(Res.string.review_reject_dialog_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                ) {
                    presetReasons.forEach { preset ->
                        OliveChoiceChip(
                            label = preset,
                            selected = reason == preset,
                            onClick = { reason = preset },
                        )
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.review_reject_reason_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(reason) }) {
                Text(
                    text = stringResource(Res.string.alert_reject_cta),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
    )
}
