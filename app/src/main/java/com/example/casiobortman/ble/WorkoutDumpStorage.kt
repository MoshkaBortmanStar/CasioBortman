package com.example.casiobortman.ble

import android.content.Context
import com.example.casiobortman.protocol.ActivityLog3515Decoder
import com.example.casiobortman.protocol.HexFormat
import java.io.File
import java.time.format.DateTimeFormatter
import java.util.Locale

data class WorkoutRawBundle(
    val dumpId: String,
    val slotBit: Int,
    val headerBytes: ByteArray,
    val dataBytes: ByteArray?,
    val lapBytes: ByteArray?
)

/**
 * Persists raw downloaded DW-H5600-1 Activity Log bundles in `context.filesDir/workout_dumps/`
 * using filenames `slot_{bit}_{yyyyMMdd_HHmmss}_header.bin`, `_data.bin`, and `_lap.bin` so
 * real watch dumps can be re-decoded locally or pulled via `adb` for protocol inspection.
 */
class WorkoutDumpStorage internal constructor(
    private val dumpDir: File
) {
    constructor(context: Context) : this(File(context.filesDir, WORKOUT_DUMPS_DIRECTORY))

    fun resolveDumpId(slotBit: Int, headerBytes: ByteArray): String? {
        val startUtc = ActivityLog3515Decoder.parseHeaderDateTime7(headerBytes, 33) ?: return null
        return "slot_${slotBit}_${startUtc.format(STAMP_FORMATTER)}"
    }

    /**
     * Returns `true` when the exact `(slotBit, startTimestamp)` workout bundle is already saved on
     * disk with a non-empty `_header.bin`, plus a non-empty `_data.bin` when [expectedLogBytes] > 0
     * and a non-empty `_lap.bin` when [expectedLapBytes] > 0.
     */
    fun hasCompleteBundle(
        slotBit: Int,
        headerBytes: ByteArray,
        expectedLogBytes: Long,
        expectedLapBytes: Long
    ): Boolean {
        val dumpId = resolveDumpId(slotBit, headerBytes) ?: return false
        val headerFile = File(dumpDir, "${dumpId}_header.bin")
        if (!headerFile.exists() || !headerFile.isFile || headerFile.length() <= 0L) {
            return false
        }
        if (expectedLogBytes > 0L) {
            val dataFile = File(dumpDir, "${dumpId}_data.bin")
            if (!dataFile.exists() || !dataFile.isFile || dataFile.length() <= 0L) {
                return false
            }
        }
        if (expectedLapBytes > 0L) {
            val lapFile = File(dumpDir, "${dumpId}_lap.bin")
            if (!lapFile.exists() || !lapFile.isFile || lapFile.length() <= 0L) {
                return false
            }
        }
        return true
    }

    fun saveWorkoutBundle(
        slotBit: Int,
        headerBytes: ByteArray,
        dataBytes: ByteArray?,
        lapBytes: ByteArray?
    ): WorkoutDumpSummary {
        if (!dumpDir.exists()) {
            dumpDir.mkdirs()
        }
        val dumpId = resolveDumpId(slotBit, headerBytes)
            ?: "slot_${slotBit}_${java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date())}"

        val headerFile = File(dumpDir, "${dumpId}_header.bin")
        headerFile.writeBytes(headerBytes)

        val dataFile = File(dumpDir, "${dumpId}_data.bin")
        if (dataBytes != null && dataBytes.isNotEmpty()) {
            dataFile.writeBytes(dataBytes)
        } else if (dataFile.exists()) {
            dataFile.delete()
        }

        val lapFile = File(dumpDir, "${dumpId}_lap.bin")
        if (lapBytes != null && lapBytes.isNotEmpty()) {
            lapFile.writeBytes(lapBytes)
        } else if (lapFile.exists()) {
            lapFile.delete()
        }

        return buildSummary(dumpId, slotBit, headerFile, dataFile, lapFile, headerBytes)
    }

    fun listBundles(): List<WorkoutDumpSummary> {
        if (!dumpDir.exists()) return emptyList()
        val headerFiles = dumpDir.listFiles { file ->
            file.isFile && file.name.endsWith("_header.bin")
        } ?: return emptyList()

        return headerFiles
            .sortedByDescending { parseStampSortKey(it.name.removeSuffix("_header.bin")) }
            .map { headerFile ->
                val dumpId = headerFile.name.removeSuffix("_header.bin")
                val slotBit = parseSlotBit(dumpId)
                val dataFile = File(dumpDir, "${dumpId}_data.bin")
                val lapFile = File(dumpDir, "${dumpId}_lap.bin")
                val preview = headerFile.inputStream().use { input ->
                    val buf = ByteArray(PREVIEW_BYTE_COUNT)
                    val read = input.read(buf)
                    if (read > 0) buf.copyOf(read) else ByteArray(0)
                }
                buildSummary(dumpId, slotBit, headerFile, dataFile, lapFile, preview)
            }
    }

    fun readBundle(dumpId: String): WorkoutRawBundle? {
        val safeId = File(dumpId).name
        val headerFile = File(dumpDir, "${safeId}_header.bin")
        if (!headerFile.exists() || !headerFile.isFile) return null
        val headerBytes = runCatching { headerFile.readBytes() }.getOrNull() ?: return null
        val dataFile = File(dumpDir, "${safeId}_data.bin")
        val lapFile = File(dumpDir, "${safeId}_lap.bin")
        val dataBytes = if (dataFile.exists() && dataFile.isFile) {
            runCatching { dataFile.readBytes() }.getOrNull()
        } else {
            null
        }
        val lapBytes = if (lapFile.exists() && lapFile.isFile) {
            runCatching { lapFile.readBytes() }.getOrNull()
        } else {
            null
        }
        return WorkoutRawBundle(
            dumpId = safeId,
            slotBit = parseSlotBit(safeId),
            headerBytes = headerBytes,
            dataBytes = dataBytes,
            lapBytes = lapBytes
        )
    }

    private fun buildSummary(
        dumpId: String,
        slotBit: Int,
        headerFile: File,
        dataFile: File,
        lapFile: File,
        previewSource: ByteArray
    ): WorkoutDumpSummary {
        val preview = if (previewSource.size > PREVIEW_BYTE_COUNT) {
            previewSource.copyOf(PREVIEW_BYTE_COUNT)
        } else {
            previewSource
        }
        return WorkoutDumpSummary(
            dumpId = dumpId,
            slotBit = slotBit,
            headerFileName = headerFile.name,
            headerSizeBytes = headerFile.length(),
            dataSizeBytes = if (dataFile.exists()) dataFile.length() else 0L,
            lapSizeBytes = if (lapFile.exists()) lapFile.length() else 0L,
            timestampMillis = headerFile.lastModified(),
            previewHex = HexFormat.toHexString(preview)
        )
    }

    private fun parseSlotBit(dumpId: String): Int {
        val match = SLOT_REGEX.find(dumpId) ?: return 0
        return match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun parseStampSortKey(dumpId: String): String {
        val match = STAMP_REGEX.find(dumpId)
        val stamp = match?.groupValues?.getOrNull(1)
        return if (stamp != null) "${stamp}_$dumpId" else "00000000_000000_$dumpId"
    }

    companion object {
        private const val WORKOUT_DUMPS_DIRECTORY = "workout_dumps"
        private const val PREVIEW_BYTE_COUNT = 16
        private val STAMP_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
        private val SLOT_REGEX = Regex("^slot_(\\d+)_")
        private val STAMP_REGEX = Regex("^slot_\\d+_(\\d{8}_\\d{6})$")
    }
}
