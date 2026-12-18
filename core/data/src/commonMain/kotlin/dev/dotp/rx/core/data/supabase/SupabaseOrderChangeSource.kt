package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.data.OrderChangeEvent
import dev.dotp.rx.core.data.OrderChangeOperation
import dev.dotp.rx.core.data.OrderChangeSource
import dev.dotp.rx.core.data.OrderChangeTable
import dev.dotp.rx.core.data.RealtimeConnectionState
import dev.dotp.rx.core.data.RealtimeSyncCoordinator
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.SupabaseClientBuilder
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun SupabaseClientBuilder.installOrderRealtime() {
    install(Realtime)
}

/**
 * Isolates all `io.github.jan.supabase.realtime.*` dependencies behind [OrderChangeSource].
 *
 * Subscribes to `orders`, `order_items`, `order_events`, and `payments` in the `public` schema,
 * relies on Supabase RLS + client-side `pharmacy_id` checks, reconnects with exponential backoff,
 * emits 15s polling fallback ticks while disconnected, refreshes on JWT changes, and tears down cleanly
 * on sign-out.
 */
class SupabaseOrderChangeSource(
    private val client: SupabaseClient,
    private val realtimeEnabled: Boolean,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : OrderChangeSource {

    private val channelMutex = Mutex()
    private var activeChannel: RealtimeChannel? = null
    private var channelCollectorJobs: List<Job> = emptyList()
    private var activePharmacyId: String? = null
    private var lastAccessToken: String? = null

    private val _events = MutableSharedFlow<OrderChangeEvent>(extraBufferCapacity = 64)
    override val events: Flow<OrderChangeEvent> = _events.asSharedFlow()

    private val coordinator = RealtimeSyncCoordinator(
        scope = scope,
        connectAction = ::connectAndSubscribe,
        disconnectAction = ::teardownChannel,
    )

    override val connectionState: StateFlow<RealtimeConnectionState> = coordinator.connectionState
    override val pollTicks: SharedFlow<Long> = coordinator.pollTicks

    init {
        if (realtimeEnabled) {
            scope.launch {
                client.auth.sessionStatus.collect { status ->
                    when (status) {
                        is SessionStatus.Authenticated -> {
                            val token = status.session.accessToken
                            val prev = lastAccessToken
                            lastAccessToken = token
                            if (prev != null && prev != token && token.isNotBlank()) {
                                onAuthTokenRefreshed(token)
                            }
                        }
                        is SessionStatus.NotAuthenticated -> {
                            lastAccessToken = null
                            if (activePharmacyId != null) {
                                stop()
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    override suspend fun start(pharmacyId: String) {
        if (pharmacyId.isBlank()) return
        activePharmacyId = pharmacyId
        if (!realtimeEnabled) {
            // Engine (e.g. MockEngine in unit tests) has no WebSocketCapability: keep coordinator disconnected
            // or avoid throwing while still keeping start/stop lifecycle safe.
            return
        }
        lastAccessToken = client.auth.currentSessionOrNull()?.accessToken
        coordinator.start(pharmacyId)
    }

    override suspend fun onAuthTokenRefreshed(accessToken: String) {
        if (!realtimeEnabled) return
        if (activePharmacyId == null || accessToken.isBlank()) return
        coordinator.reconnectNow()
    }

    override suspend fun stop() {
        activePharmacyId = null
        coordinator.stop()
    }

    private suspend fun connectAndSubscribe(pharmacyId: String) {
        if (!realtimeEnabled) return
        teardownChannel()

        val channel = client.realtime.channel("rx-pharm-orders-$pharmacyId")
        val jobs = buildList {
            add(observeTable(channel, OrderChangeTable.ORDERS, "orders", pharmacyId))
            add(observeTable(channel, OrderChangeTable.ORDER_ITEMS, "order_items", pharmacyId))
            add(observeTable(channel, OrderChangeTable.ORDER_EVENTS, "order_events", pharmacyId))
            add(observeTable(channel, OrderChangeTable.PAYMENTS, "payments", pharmacyId))
            add(
                varSeenStatusJob(channel),
            )
        }

        channelMutex.withLock {
            activeChannel = channel
            channelCollectorJobs = jobs
        }

        try {
            client.realtime.connect()
            channel.subscribe(blockUntilSubscribed = true)
            coordinator.markConnected()
        } catch (ce: CancellationException) {
            teardownChannel()
            throw ce
        } catch (t: Throwable) {
            teardownChannel()
            throw t
        }
    }

    private fun varSeenStatusJob(channel: RealtimeChannel): Job {
        var wasSubscribed = false
        return channel.status.onEach { status ->
            when (status) {
                RealtimeChannel.Status.SUBSCRIBING -> coordinator.markConnecting()
                RealtimeChannel.Status.SUBSCRIBED -> {
                    wasSubscribed = true
                    coordinator.markConnected()
                }
                RealtimeChannel.Status.UNSUBSCRIBED -> {
                    if (wasSubscribed) {
                        wasSubscribed = false
                        coordinator.notifyDisconnected()
                    }
                }
                RealtimeChannel.Status.UNSUBSCRIBING -> Unit
            }
        }.launchIn(scope)
    }

    private fun observeTable(
        channel: RealtimeChannel,
        table: OrderChangeTable,
        tableName: String,
        pharmacyId: String,
    ): Job =
        channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            this.table = tableName
        }.onEach { action ->
            val mapped = mapActionToEvent(table, action, expectedPharmacyId = pharmacyId)
            if (mapped != null) {
                _events.tryEmit(mapped)
            }
        }.launchIn(scope)

    private suspend fun teardownChannel() {
        val (channel, jobs) = channelMutex.withLock {
            val ch = activeChannel
            val js = channelCollectorJobs
            activeChannel = null
            channelCollectorJobs = emptyList()
            ch to js
        }
        jobs.forEach { it.cancel() }
        if (channel != null) {
            try {
                channel.unsubscribe()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
            try {
                client.realtime.removeChannel(channel)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
        if (activePharmacyId == null && realtimeEnabled) {
            try {
                client.realtime.disconnect()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
    }

    internal companion object {
        fun mapActionToEvent(
            table: OrderChangeTable,
            action: PostgresAction,
            expectedPharmacyId: String,
        ): OrderChangeEvent? {
            val (op, payload) = when (action) {
                is PostgresAction.Insert -> OrderChangeOperation.INSERT to action.record
                is PostgresAction.Update -> OrderChangeOperation.UPDATE to action.record
                is PostgresAction.Delete -> OrderChangeOperation.DELETE to action.oldRecord
                is PostgresAction.Select -> return null
            }
            val recordPharmacyId = payload.stringField("pharmacy_id")
            if (recordPharmacyId != null && recordPharmacyId != expectedPharmacyId) {
                return null
            }
            val recordId = payload.stringField("id")
            val orderId = when (table) {
                OrderChangeTable.ORDERS -> recordId ?: payload.stringField("order_id")
                OrderChangeTable.ORDER_ITEMS,
                OrderChangeTable.ORDER_EVENTS,
                OrderChangeTable.PAYMENTS,
                -> payload.stringField("order_id")
            }
            return OrderChangeEvent(
                table = table,
                operation = op,
                pharmacyId = recordPharmacyId,
                orderId = orderId,
                recordId = recordId,
            )
        }

        private fun JsonObject.stringField(key: String): String? =
            (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    }
}
