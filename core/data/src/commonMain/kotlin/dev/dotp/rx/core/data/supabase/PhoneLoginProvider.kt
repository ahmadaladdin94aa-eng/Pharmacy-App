package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.data.Session

/**
 * Seam for optional SMS/WhatsApp phone OTP providers (unavailable in Phase 3B email-first rollout).
 */
interface PhoneLoginProvider {
    suspend fun requestOtp(phone: String): Outcome<Unit>
    suspend fun verifyOtp(phone: String, code: String): Outcome<Session>
}

object UnavailablePhoneLoginProvider : PhoneLoginProvider {
    override suspend fun requestOtp(phone: String): Outcome<Unit> =
        Outcome.Failure(AppError.Validation("phone", "Phone OTP sign-in is disabled; use email code or Google"))

    override suspend fun verifyOtp(phone: String, code: String): Outcome<Session> =
        Outcome.Failure(AppError.Validation("phone", "Phone OTP sign-in is disabled; use email code or Google"))
}
