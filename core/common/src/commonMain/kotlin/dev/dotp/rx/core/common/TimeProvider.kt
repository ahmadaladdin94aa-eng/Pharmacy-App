package dev.dotp.rx.core.common

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

interface TimeProvider {
    fun now(): Instant
    fun nowEpochMillis(): Long = now().toEpochMilliseconds()
}

object SystemTimeProvider : TimeProvider {
    override fun now(): Instant = Clock.System.now()
}

class FixedTimeProvider(initialInstant: Instant) : TimeProvider {
    private var currentInstant: Instant = initialInstant

    override fun now(): Instant = currentInstant

    fun setNow(instant: Instant) {
        currentInstant = instant
    }

    fun advanceBy(duration: Duration) {
        currentInstant += duration
    }
}
