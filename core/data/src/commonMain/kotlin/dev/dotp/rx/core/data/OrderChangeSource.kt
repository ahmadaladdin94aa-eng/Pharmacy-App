package dev.dotp.rx.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class OrderChangeTable {
    ORDERS,
    ORDER_ITEMS,
    ORDER_EVENTS,
    PAYMENTS,
}

enum class OrderChangeOperation {
    INSERT,
    UPDATE,
    DELETE,
}

enum class RealtimeConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

data class OrderChangeEvent(
    val table: OrderChangeTable,
    val operation: OrderChangeOperation,
    val pharmacyId: String? = null,
    val orderId: String? = null,
    val recordId: String? = null,
)

object RealtimeBackoffSchedule {
    val DELAYS_MS: List<Long> = listOf(
        1_000L,
        2_000L,
        4_000L,
        8_000L,
        16_000L,
        30_000L,
    )

    const val POLL_FALLBACK_INTERVAL_MS: Long = 15_000L

    fun delayForAttempt(attemptIndex: Int): Long =
        DELAYS_MS[attemptIndex.coerceIn(0, DELAYS_MS.lastIndex)]
}

interface OrderChangeSource {
    val events: Flow<OrderChangeEvent>
    val connectionState: StateFlow<RealtimeConnectionState>
    val pollTicks: Flow<Long>

    suspend fun start(pharmacyId: String)
    suspend fun onAuthTokenRefreshed(accessToken: String)
    suspend fun stop()
}

object NoOpOrderChangeSource : OrderChangeSource {
    override val events: Flow<OrderChangeEvent> = emptyFlow()
    private val _connectionState = MutableStateFlow(RealtimeConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<RealtimeConnectionState> = _connectionState.asStateFlow()
    override val pollTicks: Flow<Long> = emptyFlow()

    override suspend fun start(pharmacyId: String) = Unit
    override suspend fun onAuthTokenRefreshed(accessToken: String) = Unit
    override suspend fun stop() = Unit
}

/**
 * Pure coroutine coordinator managing realtime reconnect backoff
 * (`1s -> 2s -> 4s -> 8s -> 16s -> 30s -> 30s`), 15s polling fallback while disconnected,
 * and clean shutdown on sign-out.
 */
class RealtimeSyncCoordinator(
    private val scope: CoroutineScope,
    private val connectAction: suspend (pharmacyId: String) -> Unit,
    private val disconnectAction: suspend () -> Unit = {},
    private val onPollTick: suspend (pharmacyId: String) -> Unit = {},
) {
    private val mutex = Mutex()
    private var activePharmacyId: String? = null
    private var connectJob: Job? = null
    private var pollJob: Job? = null
    private var reconnectSignal = Channel<Unit>(Channel.CONFLATED)

    private val _connectionState = MutableStateFlow(RealtimeConnectionState.DISCONNECTED)
    val connectionState: StateFlow<RealtimeConnectionState> = _connectionState.asStateFlow()

    private val _pollTicks = MutableSharedFlow<Long>(extraBufferCapacity = 32)
    val pollTicks: SharedFlow<Long> = _pollTicks.asSharedFlow()

    private var pollCounter: Long = 0L

    suspend fun start(pharmacyId: String) {
        if (pharmacyId.isBlank()) return
        mutex.withLock {
            if (activePharmacyId == pharmacyId && connectJob?.isActive == true) {
                return
            }
            cancelJobsLocked()
            activePharmacyId = pharmacyId
            reconnectSignal = Channel(Channel.CONFLATED)
            _connectionState.value = RealtimeConnectionState.CONNECTING

            pollJob = scope.launch {
                while (isActive && activePharmacyId == pharmacyId) {
                    delay(RealtimeBackoffSchedule.POLL_FALLBACK_INTERVAL_MS)
                    if (isActive && activePharmacyId == pharmacyId &&
                        _connectionState.value != RealtimeConnectionState.CONNECTED
                    ) {
                        pollCounter += 1L
                        _pollTicks.tryEmit(pollCounter)
                        try {
                            onPollTick(pharmacyId)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                        }
                    }
                }
            }

            connectJob = scope.launch {
                var attempt = 0
                while (isActive && activePharmacyId == pharmacyId) {
                    _connectionState.value = RealtimeConnectionState.CONNECTING
                    val attemptFailed = try {
                        connectAction(pharmacyId)
                        false
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        true
                    }

                    if (!isActive || activePharmacyId != pharmacyId) break

                    if (!attemptFailed) {
                        attempt = 0
                        // Wait until notifyDisconnected() signals a connection drop or token refresh.
                        reconnectSignal.receive()
                    }

                    if (!isActive || activePharmacyId != pharmacyId) break

                    _connectionState.value = RealtimeConnectionState.DISCONNECTED
                    val backoffMs = RealtimeBackoffSchedule.delayForAttempt(attempt)
                    attempt += 1
                    delay(backoffMs)
                }
            }
        }
    }

    fun markConnecting() {
        if (activePharmacyId != null) {
            _connectionState.value = RealtimeConnectionState.CONNECTING
        }
    }

    fun markConnected() {
        if (activePharmacyId != null) {
            _connectionState.value = RealtimeConnectionState.CONNECTED
        }
    }

    fun notifyDisconnected() {
        if (activePharmacyId != null) {
            _connectionState.value = RealtimeConnectionState.DISCONNECTED
            reconnectSignal.trySend(Unit)
        }
    }

    suspend fun reconnectNow() {
        val pid = mutex.withLock { activePharmacyId } ?: return
        stop()
        start(pid)
    }

    suspend fun stop() {
        mutex.withLock {
            activePharmacyId = null
            cancelJobsLocked()
            _connectionState.value = RealtimeConnectionState.DISCONNECTED
            try {
                disconnectAction()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
    }

    private fun cancelJobsLocked() {
        connectJob?.cancel()
        connectJob = null
        pollJob?.cancel()
        pollJob = null
        reconnectSignal.close()
    }
}
