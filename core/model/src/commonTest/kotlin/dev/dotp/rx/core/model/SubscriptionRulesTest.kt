package dev.dotp.rx.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SubscriptionRulesTest {

    private val t0 = Instant.fromEpochSeconds(1_765_000_000L) // Fixed clock baseline
    private val validUntil = t0 + 30.days

    private fun sampleSub(
        status: SubscriptionStatus,
        valid: Instant = validUntil,
        grace: Instant? = null,
    ): Subscription = Subscription(
        id = "sub-1",
        pharmacyId = "pharm-1",
        plan = "growth-egp",
        pricePiastres = 50_000L,
        status = status,
        validUntil = valid,
        graceUntil = grace,
        createdAt = t0,
        updatedAt = t0,
    )

    @Test
    fun allCrossStatusTransitionsMatchSpecification() {
        val expiredNowAfterDefaultGrace = validUntil + SubscriptionRules.DEFAULT_GRACE_DAYS.days + 1.seconds
        val beforeGraceEnds = validUntil + SubscriptionRules.DEFAULT_GRACE_DAYS.days

        for (from in SubscriptionStatus.entries) {
            for (to in SubscriptionStatus.entries) {
                if (from == to) {
                    val cur = sampleSub(from)
                    assertEquals(
                        SubscriptionDecision.Allowed,
                        SubscriptionRules.validateTransition(cur, cur.copy(plan = "updated"), t0),
                        "Same-status update for $from should remain allowed",
                    )
                    continue
                }

                when (from to to) {
                    SubscriptionStatus.TRIAL to SubscriptionStatus.ACTIVE,
                    SubscriptionStatus.ACTIVE to SubscriptionStatus.GRACE,
                    SubscriptionStatus.GRACE to SubscriptionStatus.ACTIVE -> {
                        val cur = sampleSub(from)
                        assertEquals(
                            SubscriptionDecision.Allowed,
                            SubscriptionRules.validateTransition(cur, cur.copy(status = to), t0),
                            "$from -> $to must be allowed",
                        )
                    }

                    SubscriptionStatus.TRIAL to SubscriptionStatus.SUSPENDED,
                    SubscriptionStatus.ACTIVE to SubscriptionStatus.SUSPENDED,
                    SubscriptionStatus.GRACE to SubscriptionStatus.SUSPENDED -> {
                        val cur = sampleSub(from)
                        assertIs<SubscriptionDecision.Denied>(
                            SubscriptionRules.validateTransition(cur, cur.copy(status = to), t0, reason = null),
                            "$from -> SUSPENDED with null reason must be denied",
                        )
                        assertIs<SubscriptionDecision.Denied>(
                            SubscriptionRules.validateTransition(cur, cur.copy(status = to), t0, reason = "   "),
                            "$from -> SUSPENDED with blank reason must be denied",
                        )
                        assertEquals(
                            SubscriptionDecision.Allowed,
                            SubscriptionRules.validateTransition(cur, cur.copy(status = to), t0, reason = "Non-payment hold"),
                            "$from -> SUSPENDED with non-blank reason must be allowed",
                        )
                    }

                    SubscriptionStatus.TRIAL to SubscriptionStatus.EXPIRED,
                    SubscriptionStatus.ACTIVE to SubscriptionStatus.EXPIRED,
                    SubscriptionStatus.GRACE to SubscriptionStatus.EXPIRED,
                    SubscriptionStatus.SUSPENDED to SubscriptionStatus.EXPIRED -> {
                        val cur = sampleSub(from)
                        assertIs<SubscriptionDecision.Denied>(
                            SubscriptionRules.validateTransition(cur, cur.copy(status = to), beforeGraceEnds),
                            "$from -> EXPIRED at grace deadline must be denied",
                        )
                        assertEquals(
                            SubscriptionDecision.Allowed,
                            SubscriptionRules.validateTransition(cur, cur.copy(status = to), expiredNowAfterDefaultGrace),
                            "$from -> EXPIRED past grace deadline must be allowed",
                        )
                    }

                    SubscriptionStatus.EXPIRED to SubscriptionStatus.ACTIVE,
                    SubscriptionStatus.SUSPENDED to SubscriptionStatus.ACTIVE -> {
                        val cur = sampleSub(from, valid = t0 - 10.days)
                        // Re-activating with past or current validUntil fails
                        assertIs<SubscriptionDecision.Denied>(
                            SubscriptionRules.validateTransition(cur, cur.copy(status = to, validUntil = t0), t0),
                            "$from -> ACTIVE with validUntil == now must be denied",
                        )
                        assertIs<SubscriptionDecision.Denied>(
                            SubscriptionRules.validateTransition(cur, cur.copy(status = to, validUntil = t0 - 1.seconds), t0),
                            "$from -> ACTIVE with validUntil < now must be denied",
                        )
                        // Re-activating with future validUntil succeeds
                        assertEquals(
                            SubscriptionDecision.Allowed,
                            SubscriptionRules.validateTransition(cur, cur.copy(status = to, validUntil = t0 + 1.seconds), t0),
                            "$from -> ACTIVE with future validUntil must be allowed",
                        )
                    }

                    else -> {
                        val cur = sampleSub(from)
                        assertIs<SubscriptionDecision.Denied>(
                            SubscriptionRules.validateTransition(
                                cur,
                                cur.copy(status = to, validUntil = t0 + 90.days),
                                expiredNowAfterDefaultGrace,
                                reason = "Non-blank reason",
                            ),
                            "$from -> $to must be denied",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun effectiveStatusRespectsExactValidUntilAndDefaultGraceBoundaries() {
        val trial = sampleSub(SubscriptionStatus.TRIAL)
        val active = sampleSub(SubscriptionStatus.ACTIVE)
        val graceBoundary = validUntil + SubscriptionRules.DEFAULT_GRACE_DAYS.days

        // Exactly at validUntil -> stays TRIAL / ACTIVE
        assertEquals(SubscriptionStatus.TRIAL, SubscriptionRules.effectiveStatus(trial, validUntil))
        assertEquals(SubscriptionStatus.ACTIVE, SubscriptionRules.effectiveStatus(active, validUntil))

        // 1 second after validUntil -> GRACE
        assertEquals(SubscriptionStatus.GRACE, SubscriptionRules.effectiveStatus(trial, validUntil + 1.seconds))
        assertEquals(SubscriptionStatus.GRACE, SubscriptionRules.effectiveStatus(active, validUntil + 1.seconds))

        // Exactly at validUntil + graceDays -> still GRACE
        assertEquals(SubscriptionStatus.GRACE, SubscriptionRules.effectiveStatus(trial, graceBoundary))
        assertEquals(SubscriptionStatus.GRACE, SubscriptionRules.effectiveStatus(active, graceBoundary))

        // 1 second past graceDays -> EXPIRED
        assertEquals(SubscriptionStatus.EXPIRED, SubscriptionRules.effectiveStatus(trial, graceBoundary + 1.seconds))
        assertEquals(SubscriptionStatus.EXPIRED, SubscriptionRules.effectiveStatus(active, graceBoundary + 1.seconds))
    }

    @Test
    fun explicitGraceUntilOverridesGraceDaysForEffectiveStatusAndExpiryTransition() {
        val customGraceUntil = validUntil + 3.days
        val sub = sampleSub(SubscriptionStatus.ACTIVE, grace = customGraceUntil)

        // Exactly at custom graceUntil: effective is GRACE, transitioning to EXPIRED is denied
        assertEquals(SubscriptionStatus.GRACE, SubscriptionRules.effectiveStatus(sub, customGraceUntil))
        assertIs<SubscriptionDecision.Denied>(
            SubscriptionRules.validateTransition(sub, sub.copy(status = SubscriptionStatus.EXPIRED), customGraceUntil),
        )

        // 1 second after custom graceUntil: effective is EXPIRED, transitioning to EXPIRED is allowed
        val pastCustomGrace = customGraceUntil + 1.seconds
        assertEquals(SubscriptionStatus.EXPIRED, SubscriptionRules.effectiveStatus(sub, pastCustomGrace))
        assertEquals(
            SubscriptionDecision.Allowed,
            SubscriptionRules.validateTransition(sub, sub.copy(status = SubscriptionStatus.EXPIRED), pastCustomGrace),
        )
    }
}
