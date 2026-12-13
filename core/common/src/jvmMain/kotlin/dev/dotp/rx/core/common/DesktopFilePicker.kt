package dev.dotp.rx.core.common

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.io.FilenameFilter
import java.nio.file.Files
import java.nio.file.Path

/**
 * Desktop AWT [FileDialog]-backed [FilePicker] supporting CSV open (BOM-tolerant UTF-8)
 * and "Save as" CSV export (no-BOM UTF-8).
 */
class DesktopFilePicker(
    private val parentWindow: Frame? = null,
) : FilePicker {

    override suspend fun pickFile(acceptedMimeTypes: List<String>): Outcome<PickedFile?> =
        withContext(Dispatchers.IO) {
            if (GraphicsEnvironment.isHeadless()) {
                return@withContext Outcome.Failure(AppError.Unexpected("File dialog unavailable in headless environment."))
            }
            try {
                var selectedPath: Path? = null
                java.awt.EventQueue.invokeAndWait {
                    val dialog = FileDialog(parentWindow, "Select CSV file", FileDialog.LOAD).apply {
                        if (acceptedMimeTypes.any { it.contains("csv", ignoreCase = true) }) {
                            filenameFilter = FilenameFilter { _, name ->
                                name.endsWith(".csv", ignoreCase = true)
                            }
                            file = "*.csv"
                        }
                        isVisible = true
                    }
                    val dir = dialog.directory
                    val fileName = dialog.file
                    if (!dir.isNullOrBlank() && !fileName.isNullOrBlank()) {
                        selectedPath = Path.of(dir, fileName)
                    }
                    dialog.dispose()
                }
                val path = selectedPath ?: return@withContext Outcome.Success(null)
                val rawBytes = Files.readAllBytes(path)
                // Strip UTF-8 BOM if present when reading CSV so downstream parsers get clean text.
                val cleanBytes = if (rawBytes.size >= 3 &&
                    rawBytes[0] == 0xEF.toByte() &&
                    rawBytes[1] == 0xBB.toByte() &&
                    rawBytes[2] == 0xBF.toByte()
                ) {
                    decodeUtf8BomTolerant(rawBytes).encodeToByteArray()
                } else {
                    rawBytes
                }
                Outcome.Success(
                    PickedFile(
                        fileName = path.fileName.toString(),
                        mimeType = "text/csv",
                        bytes = cleanBytes,
                    ),
                )
            } catch (t: Throwable) {
                Outcome.Failure(AppError.Unexpected(t.message ?: "Failed to read selected file.", t))
            }
        }

    override suspend fun saveFile(
        suggestedFileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Outcome<Boolean> = withContext(Dispatchers.IO) {
        if (GraphicsEnvironment.isHeadless()) {
            return@withContext Outcome.Failure(AppError.Unexpected("Save dialog unavailable in headless environment."))
        }
        try {
            var targetPath: Path? = null
            java.awt.EventQueue.invokeAndWait {
                val dialog = FileDialog(parentWindow, "Save file", FileDialog.SAVE).apply {
                    file = suggestedFileName
                    if (mimeType.contains("csv", ignoreCase = true)) {
                        filenameFilter = FilenameFilter { _, name ->
                            name.endsWith(".csv", ignoreCase = true)
                        }
                    }
                    isVisible = true
                }
                val dir = dialog.directory
                val fileName = dialog.file
                if (!dir.isNullOrBlank() && !fileName.isNullOrBlank()) {
                    targetPath = Path.of(dir, fileName)
                }
                dialog.dispose()
            }
            val path = targetPath ?: return@withContext Outcome.Success(false)
            Files.write(path, bytes)
            Outcome.Success(true)
        } catch (t: Throwable) {
            Outcome.Failure(AppError.Unexpected(t.message ?: "Failed to save file.", t))
        }
    }
}
