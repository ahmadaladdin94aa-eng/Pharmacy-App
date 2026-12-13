package dev.dotp.rx.core.common

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileKeyValueStoreTest {

    private lateinit var tempDir: Path

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("dotp-rx-kvs-test")
    }

    @AfterTest
    fun tearDown() {
        if (::tempDir.isInitialized && Files.exists(tempDir)) {
            Files.walk(tempDir)
                .sorted(Comparator.reverseOrder())
                .forEach { Files.deleteIfExists(it) }
        }
    }

    @Test
    fun roundTripAndRemovePersistAcrossStoreInstances() = runTest {
        val file = tempDir.resolve("settings.properties")
        val writer = FileKeyValueStore(file)

        writer.putString("theme", "dark")
        writer.putString("pharmacy_name_ar", "صيدلية الشفاء\nسطر ثاني")
        assertEquals("dark", writer.observeString("theme").first())

        val reader = FileKeyValueStore(file)
        assertEquals("dark", reader.getString("theme"))
        assertEquals("صيدلية الشفاء\nسطر ثاني", reader.getString("pharmacy_name_ar"))

        writer.remove("theme")
        val afterRemove = FileKeyValueStore(file)
        assertNull(afterRemove.getString("theme"))
        assertEquals("صيدلية الشفاء\nسطر ثاني", afterRemove.getString("pharmacy_name_ar"))
    }

    @Test
    fun corruptedFileStartsEmptyAndRecoversOnSubsequentWrite() = runTest {
        val file = tempDir.resolve("corrupted.properties")
        // Broken unicode escape causes java.util.Properties.load to throw IllegalArgumentException.
        Files.writeString(file, "bad_key=\\uZZZZ_corrupted_value\n", StandardCharsets.UTF_8)

        val store = FileKeyValueStore(file)
        assertNull(store.getString("bad_key"))
        assertNull(store.observeString("bad_key").first())

        store.putString("recovered", "yes")
        val reloaded = FileKeyValueStore(file)
        assertEquals("yes", reloaded.getString("recovered"))
    }

    @Test
    fun concurrentWritesPreserveAllKeysWithoutCorruption() = runTest {
        val file = tempDir.resolve("concurrent.properties")
        val store = FileKeyValueStore(file)

        coroutineScope {
            repeat(24) { idx ->
                launch(Dispatchers.IO) {
                    store.putString("key_$idx", "value_$idx")
                }
            }
        }

        val reloaded = FileKeyValueStore(file)
        for (idx in 0 until 24) {
            assertEquals("value_$idx", reloaded.getString("key_$idx"))
        }
    }

    @Test
    fun defaultDirectoryResolvesWindowsAppDataAndUnixHome() {
        val winDir = FileKeyValueStore.defaultPharmPrefsDirectory(
            osName = "Windows 11",
            appData = "C:\\Users\\Pharm\\AppData\\Roaming",
            userHome = "C:\\Users\\Pharm",
        )
        assertTrue(winDir.toString().contains("dotp-rx"))
        assertTrue(winDir.toString().endsWith("pharm"))

        val linuxDir = FileKeyValueStore.defaultPharmPrefsDirectory(
            osName = "Linux",
            appData = null,
            userHome = "/home/pharm",
        )
        assertEquals(Path.of("/home/pharm", ".dotp-rx", "pharm"), linuxDir)
    }
}
