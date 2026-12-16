package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.common.KeyValueStore
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.exception.NoSessionFoundException
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

internal val SupabaseJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = true
}

/**
 * Persists supabase-kt [UserSession] JSON inside the app's [KeyValueStore] so sessions survive
 * app restarts across Android, Desktop JVM, and iOS without storing credentials in code.
 */
class KeyValueSessionManager(
    private val keyValueStore: KeyValueStore,
    private val storageKey: String = KEY_SESSION,
) : SessionManager {

    private val mutex = Mutex()

    override suspend fun saveSession(session: UserSession) {
        mutex.withLock {
            val encoded = SupabaseJson.encodeToString(UserSession.serializer(), session)
            keyValueStore.putString(storageKey, encoded)
        }
    }

    override suspend fun loadSession(): UserSession = mutex.withLock {
        val raw = keyValueStore.getString(storageKey)?.takeIf { it.isNotBlank() }
            ?: throw NoSessionFoundException()
        runCatching {
            SupabaseJson.decodeFromString(UserSession.serializer(), raw)
        }.getOrElse { throw NoSessionFoundException() }
    }

    override suspend fun deleteSession() {
        mutex.withLock {
            keyValueStore.remove(storageKey)
        }
    }

    companion object {
        const val KEY_SESSION: String = "rx.supabase.auth.session.v1"
    }
}
