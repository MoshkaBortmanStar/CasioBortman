package com.example.casiobortman.ble

import android.content.Context
import com.example.casiobortman.protocol.HexFormat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persists raw downloaded Lifelog binary dumps in `context.filesDir/lifelog_dumps/`
 * and supports reading them back for dashboard decoding and section inspection.
 */
class LifelogDumpStorage(context: Context) {
    private val dumpDir: File = File(context.filesDir, DUMPS_DIRECTORY)

    fun saveDump(bytes: ByteArray, nowMillis: Long = System.currentTimeMillis()): LifelogDumpSummary {
        if (!dumpDir.exists()) {
            dumpDir.mkdirs()
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMillis))
        var file = File(dumpDir, "lifelog_$stamp.bin")
        var suffix = 2
        while (file.exists()) {
            file = File(dumpDir, "lifelog_${stamp}_$suffix.bin")
            suffix++
        }
        file.writeBytes(bytes)
        return toSummary(file, bytes)
    }

    fun listDumps(): List<LifelogDumpSummary> {
        if (!dumpDir.exists()) return emptyList()
        return dumpDir.listFiles { file -> file.isFile && file.name.endsWith(".bin") }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                val preview = file.inputStream().use { input ->
                    val buffer = ByteArray(PREVIEW_BYTE_COUNT)
                    val read = input.read(buffer)
                    if (read > 0) buffer.copyOf(read) else ByteArray(0)
                }
                toSummary(file, preview)
            }
            ?: emptyList()
    }

    fun readDumpBytes(fileName: String): ByteArray? {
        val safeName = File(fileName).name
        val file = File(dumpDir, safeName)
        if (!file.exists() || !file.isFile) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    private fun toSummary(file: File, previewSource: ByteArray): LifelogDumpSummary {
        val slice = if (previewSource.size > PREVIEW_BYTE_COUNT) {
            previewSource.copyOf(PREVIEW_BYTE_COUNT)
        } else {
            previewSource
        }
        return LifelogDumpSummary(
            fileName = file.name,
            absolutePath = file.absolutePath,
            sizeBytes = file.length(),
            timestampMillis = file.lastModified(),
            previewHex = HexFormat.toHexString(slice)
        )
    }

    companion object {
        private const val DUMPS_DIRECTORY = "lifelog_dumps"
        private const val PREVIEW_BYTE_COUNT = 16
    }
}
