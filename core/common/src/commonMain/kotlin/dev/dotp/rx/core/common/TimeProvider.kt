package dev.dotp.rx.core.common

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

/**
 * Mutable [TimeProvider] backed by [StateFlow] so both FakeServer expiry checks
 * and client/pharmacy countdown labels reflect clock jumps immediately.
 */
class AdvanceableTimeProvider(
    initialInstant: Instant = Clock.System.now(),
) : TimeProvider {
    private val _nowFlow = MutableStateFlow(initialInstant)
    val nowFlow: StateFlow<Instant> = _nowFlow.asStateFlow()

    override fun now(): Instant = _nowFlow.value

    fun setNow(instant: Instant) {
        _nowFlow.value = instant
    }

    fun advanceBy(duration: Duration) {
        _nowFlow.value = _nowFlow.value + duration
    }
}
