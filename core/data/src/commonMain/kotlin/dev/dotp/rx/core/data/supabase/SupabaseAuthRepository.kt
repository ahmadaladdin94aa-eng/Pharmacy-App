package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.EmailValidator
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.data.AuthConstants
import dev.dotp.rx.core.data.AuthRepository
import dev.dotp.rx.core.data.Session
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.StaffUser
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order as PostgrestSortOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Supabase Auth repository supporting:
 * - Primary Email + 6-digit OTP login (with automatic EMAIL -> SIGNUP fallback for newly invited/created accounts)
 * - Google Sign-In via ID token + raw nonce
 * - Customer profile claiming/creation and Staff invite claiming
 * - Persistent sessions via [KeyValueSessionManager]
 */
class SupabaseAuthRepository(
    private val client: SupabaseClient,
    private val defaultPharmacyId: String? = null,
    private val phoneLoginProvider: PhoneLoginProvider = UnavailablePhoneLoginProvider,
    private val defaultPharmacyIdProvider: () -> String? = { defaultPharmacyId },
    private val checkPlatformAdmin: Boolean = true,
    private val onSignedOut: suspend () -> Unit = {},
) : AuthRepository {

    private val mutex = Mutex()
    private val _session = MutableStateFlow<Session?>(null)
    override val session: Flow<Session?> = _session.asStateFlow()

    suspend fun restoreSessionIfPresent(): Session? = mutex.withLock {
        runCatching {
            val loaded = client.auth.loadFromStorage()
            if (loaded || client.auth.currentSessionOrNull() != null) {
                resolveSessionLocked()
            } else {
                val status = client.auth.sessionStatus.value
                if (status is SessionStatus.Authenticated) {
                    resolveSessionLocked()
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    suspend fun loadCustomerForSession(pharmacyId: String): Outcome<Customer?> {
        if (pharmacyId.isBlank()) {
            return Outcome.Failure(AppError.NotFound("Pharmacy"))
        }
        return try {
            val authUserId = client.auth.currentUserOrNull()?.id
                ?: client.auth.currentSessionOrNull()?.user?.id
                ?: return Outcome.Failure(AppError.Unauthorized("Please sign in first"))
            val rows = client.postgrest.from("customers").select {
                filter {
                    eq("pharmacy_id", pharmacyId)
                    eq("auth_user_id", authUserId)
                    exact("deleted_at", null)
                }
                order("created_at", PostgrestSortOrder.DESCENDING)
            }.decodeList<CustomerRow>()
            val customer = rows.firstOrNull { it.deletedAt == null }?.toDomain()
            mutex.withLock {
                val cur = _session.value
                if (cur != null && customer != null) {
                    _session.value = cur.copy(
                        userId = customer.id,
                        pharmacyId = customer.pharmacyId,
                    )
                }
            }
            Outcome.Success(customer)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun requestOtp(phone: String): Outcome<Unit> = phoneLoginProvider.requestOtp(phone)

    override suspend fun verifyOtp(phone: String, code: String): Outcome<Session> = phoneLoginProvider.verifyOtp(phone, code)

    override suspend fun sendEmailCode(email: String): Outcome<Unit> {
        val cleanEmail = EmailValidator.normalize(email)
            ?: return Outcome.Failure(AppError.Validation("email", "Enter a valid email address"))
        return try {
            client.auth.signInWith(OTP) {
                this.email = cleanEmail
                this.createUser = true
            }
            Outcome.Success(Unit)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun verifyEmailCode(email: String, code: String): Outcome<Session> {
        val cleanEmail = EmailValidator.normalize(email)
            ?: return Outcome.Failure(AppError.Validation("email", "Enter a valid email address"))
        val cleanCode = code.trim()
        if (cleanCode.length != AuthConstants.EMAIL_OTP_LENGTH || !cleanCode.all { it.isDigit() }) {
            return Outcome.Failure(AppError.Validation("code", "Enter a valid 6-digit verification code"))
        }

        return try {
            try {
                client.auth.verifyEmailOtp(
                    type = OtpType.Email.EMAIL,
                    email = cleanEmail,
                    token = cleanCode,
                )
            } catch (primary: Throwable) {
                if (shouldRetryWithSignupType(primary)) {
                    client.auth.verifyEmailOtp(
                        type = OtpType.Email.SIGNUP,
                        email = cleanEmail,
                        token = cleanCode,
                    )
                } else {
                    throw primary
                }
            }
            mutex.withLock {
                Outcome.Success(resolveSessionLocked())
            }
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun signInWithGoogle(idToken: String, rawNonce: String): Outcome<Session> {
        if (idToken.isBlank() || rawNonce.isBlank()) {
            return Outcome.Failure(AppError.Validation("idToken", "Google ID token and nonce are required"))
        }
        return try {
            client.auth.signInWith(IDToken) {
                provider = Google
                this.idToken = idToken
                this.nonce = rawNonce
            }
            mutex.withLock {
                Outcome.Success(resolveSessionLocked())
            }
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun claimOrCreateCustomerProfile(
        pharmacyId: String,
        fullName: String,
        phone: String,
    ): Outcome<Customer> {
        val cleanName = fullName.trim().ifEmpty { "Customer" }
        val normalizedPhone = PhoneValidator.normalizeEgyptianMobile(phone)
            ?: return Outcome.Failure(AppError.Validation("phone", "Enter a valid Egyptian mobile number"))
        return try {
            val authUserId = client.auth.currentUserOrNull()?.id
                ?: client.auth.currentSessionOrNull()?.user?.id
                ?: return Outcome.Failure(AppError.Unauthorized("Please sign in first"))

            val rpcResult = client.postgrest.rpc(
                function = "claim_or_create_customer_profile",
                parameters = buildJsonObject {
                    put("p_pharmacy_id", pharmacyId)
                    put("p_full_name", cleanName)
                    put("p_phone", normalizedPhone)
                },
            )
            val parsed = SupabaseJson.parseToJsonElement(rpcResult.data)
            val customerRow = SupabaseJson.decodeFromJsonElement(
                CustomerRow.serializer(),
                if (parsed is kotlinx.serialization.json.JsonArray) parsed.first() else parsed,
            )

            val domain = customerRow.toDomain()
            mutex.withLock {
                val cur = _session.value
                _session.value = Session(
                    userId = domain.id,
                    role = cur?.role,
                    pharmacyId = domain.pharmacyId,
                    isPlatformAdmin = cur?.isPlatformAdmin ?: false,
                    email = cur?.email ?: client.auth.currentUserOrNull()?.email,
                )
            }
            Outcome.Success(domain)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun claimStaffInvite(): Outcome<StaffUser?> {
        return try {
            val authUser = client.auth.currentUserOrNull()
                ?: client.auth.currentSessionOrNull()?.user
                ?: return Outcome.Failure(AppError.Unauthorized("Please sign in first"))

            val claimedRow = claimOrFetchStaffRow(authUser.id)
            val staff = claimedRow?.toDomain()
            mutex.withLock {
                val cur = _session.value
                if (staff != null) {
                    _session.value = Session(
                        userId = staff.id,
                        role = staff.role,
                        pharmacyId = staff.pharmacyId,
                        isPlatformAdmin = cur?.isPlatformAdmin ?: false,
                        email = cur?.email ?: authUser.email,
                    )
                }
            }
            Outcome.Success(staff)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun signOut(): Outcome<Unit> {
        return try {
            try {
                onSignedOut()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
            try {
                client.auth.signOut()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
            try {
                client.auth.sessionManager.deleteSession()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
            mutex.withLock {
                _session.value = null
            }
            Outcome.Success(Unit)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    private suspend fun claimOrFetchStaffRow(authUserId: String): StaffUserRow? {
        val rpcRes = client.postgrest.rpc("claim_staff_invite")
        val trimmed = rpcRes.data.trim()
        val fromRpc = if (trimmed.isNotEmpty() && trimmed != "null" && trimmed != "[]") {
            val parsed = SupabaseJson.parseToJsonElement(trimmed)
            when (parsed) {
                is kotlinx.serialization.json.JsonArray ->
                    parsed.firstOrNull()?.takeIf { it is kotlinx.serialization.json.JsonObject }?.let {
                        SupabaseJson.decodeFromJsonElement(StaffUserRow.serializer(), it)
                    }
                is kotlinx.serialization.json.JsonObject ->
                    if ("id" in parsed) {
                        SupabaseJson.decodeFromJsonElement(StaffUserRow.serializer(), parsed)
                    } else {
                        null
                    }
                else -> null
            }
        } else {
            null
        }
        if (fromRpc != null && fromRpc.deletedAt == null && fromRpc.isActive) {
            return fromRpc
        }
        return client.postgrest.from("staff_users").select {
            filter {
                eq("auth_user_id", authUserId)
                eq("is_active", true)
            }
        }.decodeList<StaffUserRow>().firstOrNull { it.deletedAt == null }
    }

    private suspend fun resolveSessionLocked(): Session {
        val currentSession = client.auth.currentSessionOrNull()
        val authUser = client.auth.currentUserOrNull() ?: currentSession?.user
        val authUserId = authUser?.id.orEmpty()
        val email = authUser?.email

        // 1. Check platform_admins membership only when enabled (disabled in Pharm/Client apps)
        val isAdmin = if (checkPlatformAdmin && authUserId.isNotEmpty()) {
            try {
                client.postgrest.from("platform_admins").select {
                    filter {
                        eq("auth_user_id", authUserId)
                        eq("is_active", true)
                    }
                }.decodeList<PlatformAdminRow>().any { it.isActive }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }

        // 2. Claim / load staff link
        val staff = if (authUserId.isNotEmpty()) {
            try {
                claimOrFetchStaffRow(authUserId)?.toDomain()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }

        val resolvedPharmacyId = defaultPharmacyIdProvider()?.takeIf { it.isNotBlank() } ?: defaultPharmacyId

        // 3. Otherwise load customer row scoped to resolvedPharmacyId if present
        val customer = if (!isAdmin && staff == null && authUserId.isNotEmpty()) {
            runCatching {
                client.postgrest.from("customers").select {
                    filter {
                        eq("auth_user_id", authUserId)
                        if (!resolvedPharmacyId.isNullOrBlank()) {
                            eq("pharmacy_id", resolvedPharmacyId)
                        }
                        exact("deleted_at", null)
                    }
                    order("created_at", PostgrestSortOrder.DESCENDING)
                }.decodeList<CustomerRow>().firstOrNull { it.deletedAt == null }?.toDomain()
            }.getOrNull()
        } else {
            null
        }

        val resolved = when {
            isAdmin -> Session(
                userId = staff?.id ?: authUserId,
                role = staff?.role,
                pharmacyId = staff?.pharmacyId,
                isPlatformAdmin = true,
                email = email,
            )
            staff != null -> Session(
                userId = staff.id,
                role = staff.role,
                pharmacyId = staff.pharmacyId,
                isPlatformAdmin = false,
                email = email ?: staff.email,
            )
            customer != null -> Session(
                userId = customer.id,
                role = null,
                pharmacyId = customer.pharmacyId,
                isPlatformAdmin = false,
                email = email,
            )
            else -> Session(
                userId = authUserId,
                role = null,
                pharmacyId = resolvedPharmacyId,
                isPlatformAdmin = false,
                email = email,
            )
        }
        _session.value = resolved
        return resolved
    }

    private fun shouldRetryWithSignupType(t: Throwable): Boolean {
        val text = buildString {
            append(t.message.orEmpty())
            if (t is AuthRestException) {
                append(' ').append(t.errorCode?.value.orEmpty()).append(' ').append(t.errorDescription)
            }
        }.lowercase()
        return text.contains("signup") ||
            text.contains("otp_expired") ||
            text.contains("token has expired or is invalid") ||
            text.contains("user not found") ||
            text.contains("invalid otp")
    }
}
