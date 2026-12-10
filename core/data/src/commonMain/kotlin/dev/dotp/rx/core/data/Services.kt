package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface StorageService {
    suspend fun uploadPrivate(
        pharmacyId: String,
        pathPrefix: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Outcome<String>

    suspend fun createSignedUrl(
        pharmacyId: String,
        storagePath: String,
        expiresInSeconds: Int = 300,
    ): Outcome<String>

    suspend fun deleteObject(
        pharmacyId: String,
        storagePath: String,
    ): Outcome<Unit>
}

interface PushService {
    suspend fun sendNotification(
        pharmacyId: String,
        userId: String,
        title: String,
        body: String,
        data: Map<String, String> = emptyMap(),
    ): Outcome<Unit>
}

class InMemoryStorageService(
    private val tokenGenerator: () -> String,
) : StorageService {

    private data class StoredObject(
        val pharmacyId: String,
        val mimeType: String,
        val sizeBytes: Int,
    )

    private val mutex = Mutex()
    private val objects = mutableMapOf<String, StoredObject>()

    override suspend fun uploadPrivate(
        pharmacyId: String,
        pathPrefix: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Outcome<String> = mutex.withLock {
        if (bytes.isEmpty()) {
            return@withLock Outcome.Failure(AppError.Validation("bytes", "Uploaded file cannot be empty"))
        }
        val cleanPrefix = pathPrefix.trim('/')
        val cleanName = fileName.trim('/').ifBlank { "file.bin" }
        val storagePath = "private/$pharmacyId/$cleanPrefix/${tokenGenerator()}_$cleanName"
        objects[storagePath] = StoredObject(
            pharmacyId = pharmacyId,
            mimeType = mimeType,
            sizeBytes = bytes.size,
        )
        Outcome.Success(storagePath)
    }

    override suspend fun createSignedUrl(
        pharmacyId: String,
        storagePath: String,
        expiresInSeconds: Int,
    ): Outcome<String> = mutex.withLock {
        val obj = objects[storagePath]
            ?: return@withLock Outcome.Failure(AppError.NotFound("StorageObject", storagePath))
        if (obj.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Forbidden("Cross-tenant storage access denied"))
        }
        Outcome.Success("signed://private/$storagePath?token=${tokenGenerator()}&exp=$expiresInSeconds")
    }

    override suspend fun deleteObject(
        pharmacyId: String,
        storagePath: String,
    ): Outcome<Unit> = mutex.withLock {
        val obj = objects[storagePath]
            ?: return@withLock Outcome.Failure(AppError.NotFound("StorageObject", storagePath))
        if (obj.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Forbidden("Cross-tenant storage delete denied"))
        }
        objects.remove(storagePath)
        Outcome.Success(Unit)
    }
}

data class SentPushMessage(
    val pharmacyId: String,
    val userId: String,
    val title: String,
    val body: String,
    val data: Map<String, String>,
)

class InMemoryPushService : PushService {
    private val _sentMessages = MutableStateFlow<List<SentPushMessage>>(emptyList())
    val sentMessages: StateFlow<List<SentPushMessage>> = _sentMessages.asStateFlow()

    override suspend fun sendNotification(
        pharmacyId: String,
        userId: String,
        title: String,
        body: String,
        data: Map<String, String>,
    ): Outcome<Unit> {
        _sentMessages.value = _sentMessages.value + SentPushMessage(
            pharmacyId = pharmacyId,
            userId = userId,
            title = title,
            body = body,
            data = data,
        )
        return Outcome.Success(Unit)
    }
}
