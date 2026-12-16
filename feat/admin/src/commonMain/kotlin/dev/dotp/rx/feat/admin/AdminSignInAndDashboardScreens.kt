package dev.dotp.rx.feat.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import dev.dotp.rx.core.design.ConfirmDialog
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveListRow
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.PriceText
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.UserPreferencesSection
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.formatPiastresForLocale
import dev.dotp.rx.core.design.localizedAppError
import dev.dotp.rx.core.design.rememberGoogleSignInLauncher
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.SubscriptionStatus
import dev.dotp.rx.feat.admin.resources.Res
import dev.dotp.rx.feat.admin.resources.dashboard_active_subs_count
import dev.dotp.rx.feat.admin.resources.dashboard_confirmed_sales
import dev.dotp.rx.feat.admin.resources.dashboard_create_pharmacy
import dev.dotp.rx.feat.admin.resources.dashboard_customers_lookup
import dev.dotp.rx.feat.admin.resources.dashboard_orders_24h
import dev.dotp.rx.feat.admin.resources.dashboard_orders_7d
import dev.dotp.rx.feat.admin.resources.dashboard_orders_count
import dev.dotp.rx.feat.admin.resources.dashboard_pending_count
import dev.dotp.rx.feat.admin.resources.dashboard_per_pharmacy_orders
import dev.dotp.rx.feat.admin.resources.dashboard_per_pharmacy_section
import dev.dotp.rx.feat.admin.resources.dashboard_pharmacies_count
import dev.dotp.rx.feat.admin.resources.dashboard_quick_actions
import dev.dotp.rx.feat.admin.resources.dashboard_sign_out_cta
import dev.dotp.rx.feat.admin.resources.dashboard_sign_out_message
import dev.dotp.rx.feat.admin.resources.dashboard_sign_out_title
import dev.dotp.rx.feat.admin.resources.dashboard_sub_breakdown
import dev.dotp.rx.feat.admin.resources.dashboard_sub_status_count
import dev.dotp.rx.feat.admin.resources.dashboard_title
import dev.dotp.rx.feat.admin.resources.dashboard_whitelabel_helper
import dev.dotp.rx.feat.admin.resources.signin_change_email
import dev.dotp.rx.feat.admin.resources.signin_continue_google
import dev.dotp.rx.feat.admin.resources.signin_debug_fill_admin
import dev.dotp.rx.feat.admin.resources.signin_debug_fill_admin_email
import dev.dotp.rx.feat.admin.resources.signin_email_label
import dev.dotp.rx.feat.admin.resources.signin_email_placeholder
import dev.dotp.rx.feat.admin.resources.signin_non_admin_email_error
import dev.dotp.rx.feat.admin.resources.signin_non_admin_error
import dev.dotp.rx.feat.admin.resources.signin_otp_label
import dev.dotp.rx.feat.admin.resources.signin_otp_placeholder
import dev.dotp.rx.feat.admin.resources.signin_phone_label
import dev.dotp.rx.feat.admin.resources.signin_phone_placeholder
import dev.dotp.rx.feat.admin.resources.signin_resend_ready
import dev.dotp.rx.feat.admin.resources.signin_resend_wait
import dev.dotp.rx.feat.admin.resources.signin_send_email_code
import dev.dotp.rx.feat.admin.resources.signin_send_otp
import dev.dotp.rx.feat.admin.resources.signin_subtitle
import dev.dotp.rx.feat.admin.resources.signin_title
import dev.dotp.rx.feat.admin.resources.signin_use_demo_phone
import dev.dotp.rx.feat.admin.resources.signin_use_email_instead
import dev.dotp.rx.feat.admin.resources.signin_verify_cta
import org.jetbrains.compose.resources.stringResource

// Derived from Olive Moss design system / PharmSignInScreen pattern
@Composable
fun AdminSignInScreen(
    viewModel: AdminSignInViewModel,
    debugTools: Boolean,
    backendMode: BackendMode,
    googleWebClientId: String,
    onSignedIn: () -> Unit,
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
                AdminSignInEvent.SignedIn -> onSignedIn()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.signin_title)) },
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
                text = stringResource(Res.string.signin_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val appError = state.appError
            if (state.isNonAdminRejected) {
                InfoBanner(
                    message = stringResource(
                        if (!usePhoneFallback || backendMode != BackendMode.FAKE) {
                            Res.string.signin_non_admin_email_error
                        } else {
                            Res.string.signin_non_admin_error
                        },
                    ),
                    tone = BannerTone.ERROR,
                )
            } else if (appError != null) {
                InfoBanner(
                    message = localizedAppError(appError),
                    tone = BannerTone.ERROR,
                )
            } else if (!state.errorMessage.isNullOrBlank()) {
                InfoBanner(
                    message = state.errorMessage.orEmpty(),
                    tone = BannerTone.ERROR,
                )
            }

            if (!usePhoneFallback || backendMode != BackendMode.FAKE) {
                OutlinedTextField(
                    value = state.emailInput,
                    onValueChange = viewModel::onEmailChanged,
                    enabled = !state.emailOtpSent && !state.isSubmitting,
                    label = { Text(stringResource(Res.string.signin_email_label)) },
                    placeholder = { Text(stringResource(Res.string.signin_email_placeholder)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { viewModel.sendEmailCode() }),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!state.emailOtpSent) {
                    PrimaryButton(
                        text = stringResource(Res.string.signin_send_email_code),
                        onClick = viewModel::sendEmailCode,
                        enabled = state.canSendEmailCode,
                        loading = state.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = state.emailOtpInput,
                        onValueChange = viewModel::onEmailOtpChanged,
                        enabled = !state.isSubmitting,
                        label = { Text(stringResource(Res.string.signin_otp_label)) },
                        placeholder = { Text(stringResource(Res.string.signin_otp_placeholder)) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { viewModel.verifyEmailCode() }),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    PrimaryButton(
                        text = stringResource(Res.string.signin_verify_cta),
                        onClick = viewModel::verifyEmailCode,
                        enabled = state.canVerifyEmailCode,
                        loading = state.isSubmitting,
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
                            enabled = state.emailResendCooldownSeconds == 0 && !state.isSubmitting,
                        )
                        TextAction(
                            text = stringResource(Res.string.signin_change_email),
                            onClick = viewModel::editEmail,
                            enabled = !state.isSubmitting,
                        )
                    }
                }

                if (googleLauncher != null) {
                    SecondaryButton(
                        text = stringResource(Res.string.signin_continue_google),
                        onClick = googleLauncher,
                        enabled = !state.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (debugTools && backendMode == BackendMode.FAKE) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    TextAction(
                        text = stringResource(Res.string.signin_debug_fill_admin_email),
                        onClick = viewModel::fillDemoAdminEmail,
                    )
                }

                if (backendMode == BackendMode.FAKE) {
                    TextAction(
                        text = stringResource(Res.string.signin_use_demo_phone),
                        onClick = { usePhoneFallback = true },
                        enabled = !state.isSubmitting,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            } else {
                OutlinedTextField(
                    value = state.phoneInput,
                    onValueChange = viewModel::onPhoneChanged,
                    label = { Text(stringResource(Res.string.signin_phone_label)) },
                    placeholder = { Text(stringResource(Res.string.signin_phone_placeholder)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = state.otpInput,
                    onValueChange = viewModel::onOtpChanged,
                    label = { Text(stringResource(Res.string.signin_otp_label)) },
                    placeholder = { Text(stringResource(Res.string.signin_otp_placeholder)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!state.otpSent) {
                    SecondaryButton(
                        text = stringResource(Res.string.signin_send_otp),
                        onClick = viewModel::sendOtp,
                        enabled = !state.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                PrimaryButton(
                    text = stringResource(Res.string.signin_verify_cta),
                    onClick = viewModel::verifyOtp,
                    loading = state.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (debugTools) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    TextAction(
                        text = stringResource(Res.string.signin_debug_fill_admin),
                        onClick = viewModel::fillDemoAdminPhone,
                    )
                }

                TextAction(
                    text = stringResource(Res.string.signin_use_email_instead),
                    onClick = { usePhoneFallback = false },
                    enabled = !state.isSubmitting,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

// Derived from Olive Moss design system / PharmAccountScreen pattern
@Composable
fun AdminDashboardScreen(
    viewModel: AdminDashboardViewModel,
    onOpenRoute: (AdminRoute) -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val language = LocalLocale.current.language
    var showSignOutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AdminDashboardEvent.SignedOut -> onSignedOut()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.dashboard_title)) },
        bottomBar = {
            AdminBottomDock(
                selectedKey = "dashboard",
                pendingOrdersCount = state.pendingOrders,
                onNavigateTab = onOpenRoute,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            val metrics = state.metrics
            val isArabic = isArabicUiLocale()

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                MetricTile(
                    label = stringResource(Res.string.dashboard_pharmacies_count),
                    value = formatDigitsForLocale(metrics.totalPharmacies, language),
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(Res.string.dashboard_active_subs_count),
                    value = formatDigitsForLocale(state.activeSubscriptions, language),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                MetricTile(
                    label = stringResource(Res.string.dashboard_orders_24h),
                    value = formatDigitsForLocale(metrics.ordersLast24h, language),
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(Res.string.dashboard_orders_7d),
                    value = formatDigitsForLocale(metrics.ordersLast7d, language),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                MetricTile(
                    label = stringResource(Res.string.dashboard_orders_count),
                    value = formatDigitsForLocale(metrics.totalOrders, language),
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(Res.string.dashboard_pending_count),
                    value = formatDigitsForLocale(metrics.pendingOrders, language),
                    modifier = Modifier.weight(1f),
                )
            }
            MetricTile(
                label = stringResource(Res.string.dashboard_confirmed_sales),
                value = formatPiastresForLocale(metrics.confirmedDeliveredSalesPiastres, language),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader(title = stringResource(Res.string.dashboard_sub_breakdown))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                SubscriptionStatus.entries.forEach { st ->
                    val count = metrics.pharmacyCountsByEffectiveStatus[st] ?: 0
                    Surface(
                        shape = OliveShapeTokens.md,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Text(
                            text = stringResource(
                                Res.string.dashboard_sub_status_count,
                                subscriptionStatusLabel(st),
                                formatDigitsForLocale(count, language),
                            ),
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            modifier = Modifier.padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
                        )
                    }
                }
            }

            if (metrics.perPharmacyRows.isNotEmpty()) {
                SectionHeader(title = stringResource(Res.string.dashboard_per_pharmacy_section))
                metrics.perPharmacyRows.forEach { row ->
                    Surface(
                        shape = OliveShapeTokens.lg,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenRoute(AdminRoute.PharmacyDetail(row.pharmacy.id)) },
                    ) {
                        Column(
                            modifier = Modifier.padding(OliveSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isArabic) row.pharmacy.nameAr else row.pharmacy.nameEn,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                row.effectiveSubscriptionStatus?.let { st ->
                                    Text(
                                        text = subscriptionStatusLabel(st),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(
                                        Res.string.dashboard_per_pharmacy_orders,
                                        formatDigitsForLocale(row.ordersLast24h, language),
                                        formatDigitsForLocale(row.ordersLast7d, language),
                                        formatDigitsForLocale(row.totalOrders, language),
                                    ),
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                PriceText(piastres = row.confirmedDeliveredSalesPiastres)
                            }
                        }
                    }
                }
            }

            SectionHeader(title = stringResource(Res.string.dashboard_quick_actions))
            OliveListRow(
                title = stringResource(Res.string.dashboard_create_pharmacy),
                leadingIcon = OliveIcons.Add,
                trailing = { Icon(OliveIcons.ChevronForward, contentDescription = null) },
                onClick = { onOpenRoute(AdminRoute.CreatePharmacy) },
            )
            OliveListRow(
                title = stringResource(Res.string.dashboard_customers_lookup),
                leadingIcon = OliveIcons.Account,
                trailing = { Icon(OliveIcons.ChevronForward, contentDescription = null) },
                onClick = { onOpenRoute(AdminRoute.Customers) },
            )
            OliveListRow(
                title = stringResource(Res.string.dashboard_whitelabel_helper),
                leadingIcon = OliveIcons.Settings,
                trailing = { Icon(OliveIcons.ChevronForward, contentDescription = null) },
                onClick = { onOpenRoute(AdminRoute.WhiteLabelHelper) },
            )

            UserPreferencesSection(
                settings = state.userSettings,
                onSelectThemeMode = viewModel::setThemeMode,
                onSelectFontPreference = viewModel::setFontPreference,
                showLanguageRow = true,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SecondaryButton(
                text = stringResource(Res.string.dashboard_sign_out_cta),
                onClick = { showSignOutConfirm = true },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(OliveSpacing.md))
        }
    }

    if (showSignOutConfirm) {
        ConfirmDialog(
            title = stringResource(Res.string.dashboard_sign_out_title),
            message = stringResource(Res.string.dashboard_sign_out_message),
            confirmLabel = stringResource(Res.string.dashboard_sign_out_cta),
            destructive = true,
            onConfirm = {
                showSignOutConfirm = false
                viewModel.signOut()
            },
            onDismiss = { showSignOutConfirm = false },
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = OliveShapeTokens.lg,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
        ) {
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = value, style = MaterialTheme.typography.headlineSmall.tabular(), color = MaterialTheme.colorScheme.primary)
        }
    }
}
