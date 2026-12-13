package dev.dotp.rx.core.common

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.Properties

/**
 * File-backed [KeyValueStore] for JVM / Windows desktop.
 *
 * Uses UTF-8 `.properties` persistence with atomic temp-file + rename writes and starts empty
 * without crashing if the backing file does not exist or is corrupted.
 */
class FileKeyValueStore(
    private val file: Path = defaultPharmPrefsDirectory().resolve(DEFAULT_FILE_NAME),
) : KeyValueStore {

    private val writeMutex = Mutex()
    private val snapshot = MutableStateFlow(readInitialSafe(file))

    override suspend fun getString(key: String): String? = snapshot.value[key]

    override suspend fun putString(key: String, value: String) {
        writeMutex.withLock {
            val updated = snapshot.value + (key to value)
            persistAtomically(updated)
            snapshot.value = updated
        }
    }

    override suspend fun remove(key: String) {
        writeMutex.withLock {
            if (!snapshot.value.containsKey(key)) return@withLock
            val updated = snapshot.value - key
            persistAtomically(updated)
            snapshot.value = updated
        }
    }

    override fun observeString(key: String): Flow<String?> =
        snapshot.map { it[key] }.distinctUntilChanged()

    private suspend fun persistAtomically(entries: Map<String, String>) = withContext(Dispatchers.IO) {
        val parent = file.parent
        if (parent != null) {
            Files.createDirectories(parent)
        }
        val props = Properties()
        for ((k, v) in entries) {
            props.setProperty(k, v)
        }
        val tempFile = Files.createTempFile(parent ?: Path.of("."), "prefs-", ".tmp")
        try {
            Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8).use { writer ->
                props.store(writer, "dotp-rx pharmacy preferences")
            }
            try {
                Files.move(
                    tempFile,
                    file,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tempFile, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(tempFile)
        }
    }

    private fun readInitialSafe(path: Path): Map<String, String> {
        if (!Files.exists(path)) return emptyMap()
        return try {
            val props = Properties()
            Files.newBufferedReader(path, StandardCharsets.UTF_8).use { reader ->
                props.load(reader)
            }
            buildMap {
                for (name in props.stringPropertyNames()) {
                    put(name, props.getProperty(name))
                }
            }
        } catch (_: Throwable) {
            // Corrupted or unreadable file: start empty cleanly rather than crashing startup.
            emptyMap()
        }
    }

    companion object {
        const val DEFAULT_FILE_NAME: String = "settings.properties"

        fun defaultPharmPrefsDirectory(
            osName: String = System.getProperty("os.name").orEmpty(),
            appData: String? = System.getenv("APPDATA"),
            userHome: String = System.getProperty("user.home").orEmpty(),
        ): Path {
            val isWindows = osName.contains("win", ignoreCase = true)
            return if (isWindows && !appData.isNullOrBlank()) {
                Path.of(appData, "dotp-rx", "pharm")
            } else {
                Path.of(userHome, ".dotp-rx", "pharm")
            }
        }
    }
}
