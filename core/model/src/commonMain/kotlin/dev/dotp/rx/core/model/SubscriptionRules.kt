package dev.dotp.rx.core.model

import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

sealed interface SubscriptionDecision {
    data object Allowed : SubscriptionDecision
    data class Denied(val message: String) : SubscriptionDecision
}

/**
 * Pure domain rules governing subscription lifecycle transitions and effective status evaluation.
 * Zero I/O and zero system clock reads; callers inject [now].
 */
object SubscriptionRules {

    const val DEFAULT_GRACE_DAYS: Int = 7

    fun graceDeadline(
        subscription: Subscription,
        graceDays: Int = DEFAULT_GRACE_DAYS,
    ): Instant {
        require(graceDays >= 0) { "graceDays must be non-negative" }
        return subscription.graceUntil ?: (subscription.validUntil + graceDays.days)
    }

    /**
     * Computes the time-evaluated status for [subscription] at [now].
     *
     * - [SubscriptionStatus.SUSPENDED] and [SubscriptionStatus.EXPIRED] remain unchanged.
     * - [SubscriptionStatus.TRIAL] / [SubscriptionStatus.ACTIVE] at or before [Subscription.validUntil] remain as stored;
     *   after [Subscription.validUntil] and at or before [graceDeadline], they evaluate to [SubscriptionStatus.GRACE];
     *   strictly past [graceDeadline], they evaluate to [SubscriptionStatus.EXPIRED].
     * - [SubscriptionStatus.GRACE] at or before [graceDeadline] remains [SubscriptionStatus.GRACE];
     *   strictly past [graceDeadline], it evaluates to [SubscriptionStatus.EXPIRED].
     */
    fun effectiveStatus(
        subscription: Subscription,
        now: Instant,
        graceDays: Int = DEFAULT_GRACE_DAYS,
    ): SubscriptionStatus {
        val deadline = graceDeadline(subscription, graceDays)
        return when (subscription.status) {
            SubscriptionStatus.SUSPENDED -> SubscriptionStatus.SUSPENDED
            SubscriptionStatus.EXPIRED -> SubscriptionStatus.EXPIRED
            SubscriptionStatus.GRACE -> {
                if (now > deadline) SubscriptionStatus.EXPIRED else SubscriptionStatus.GRACE
            }
            SubscriptionStatus.TRIAL,
            SubscriptionStatus.ACTIVE -> {
                when {
                    now <= subscription.validUntil -> subscription.status
                    now <= deadline -> SubscriptionStatus.GRACE
                    else -> SubscriptionStatus.EXPIRED
                }
            }
        }
    }

    /**
     * Validates a platform admin update from [current] subscription to [next] at [now].
     *
     * Same-status updates (e.g., changing `plan` or extending `validUntil` without changing `status`)
     * are allowed; cross-status transitions follow:
     * - `TRIAL -> ACTIVE`
     * - `ACTIVE -> GRACE`
     * - `GRACE -> ACTIVE`
     * - `TRIAL / ACTIVE / GRACE -> SUSPENDED` only when [reason] is non-blank
     * - `SUSPENDED -> ACTIVE` only when `next.validUntil > now`
     * - `any -> EXPIRED` only when `now > graceDeadline(current, graceDays)`
     * - `EXPIRED -> ACTIVE` only when `next.validUntil > now`
     */
    fun validateTransition(
        current: Subscription,
        next: Subscription,
        now: Instant,
        graceDays: Int = DEFAULT_GRACE_DAYS,
        reason: String? = null,
    ): SubscriptionDecision {
        val from = current.status
        val to = next.status
        if (from == to) {
            return SubscriptionDecision.Allowed
        }

        return when {
            from == SubscriptionStatus.TRIAL && to == SubscriptionStatus.ACTIVE ->
                SubscriptionDecision.Allowed
            from == SubscriptionStatus.ACTIVE && to == SubscriptionStatus.GRACE ->
                SubscriptionDecision.Allowed
            from == SubscriptionStatus.GRACE && to == SubscriptionStatus.ACTIVE ->
                SubscriptionDecision.Allowed
            (from == SubscriptionStatus.TRIAL || from == SubscriptionStatus.ACTIVE || from == SubscriptionStatus.GRACE) &&
                to == SubscriptionStatus.SUSPENDED -> {
                if (!reason.isNullOrBlank()) {
                    SubscriptionDecision.Allowed
                } else {
                    SubscriptionDecision.Denied(
                        "Suspending a subscription ($from -> SUSPENDED) requires a non-blank reason",
                    )
                }
            }
            (from == SubscriptionStatus.EXPIRED || from == SubscriptionStatus.SUSPENDED) &&
                to == SubscriptionStatus.ACTIVE -> {
                if (next.validUntil > now) {
                    SubscriptionDecision.Allowed
                } else {
                    SubscriptionDecision.Denied(
                        "Transitioning $from -> ACTIVE requires next.validUntil (${next.validUntil}) to be strictly after now ($now)",
                    )
                }
            }
            to == SubscriptionStatus.EXPIRED -> {
                val deadline = graceDeadline(current, graceDays)
                if (now > deadline) {
                    SubscriptionDecision.Allowed
                } else {
                    SubscriptionDecision.Denied(
                        "Cannot transition $from -> EXPIRED before grace deadline ($deadline) at $now",
                    )
                }
            }
            else -> SubscriptionDecision.Denied("Subscription transition $from -> $to is not allowed")
        }
    }
}
