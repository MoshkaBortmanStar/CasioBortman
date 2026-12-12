package com.example.casiobortman.protocol

import jp.co.casio.crc.CrcCalculator
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.experimental.inv

class LifelogProtocolTest {

    private val deterministicSumCrc = CrcCalculator { length, data ->
        var acc = 0
        for (i in 0 until length) {
            acc = (acc + (data[i].toInt() and 0xFF)) and 0xFFFF
        }
        acc
    }

    @Test
    fun drspLifelog_roundTripsCommandCategoryIdAndTotalLength() {
        val encoded = LifelogProtocol.encodeDrspLifelog(
            command = LifelogProtocol.DRSP_CMD_START_TRANSACTION,
            category = LifelogProtocol.CATEGORY_LIFELOG,
            id = 2,
            totalLength = 4096
        )

        val decoded = LifelogProtocol.decodeDrspLifelog(encoded)
        assertEquals(LifelogProtocol.DRSP_CMD_START_TRANSACTION, decoded.command)
        assertEquals(LifelogProtocol.CATEGORY_LIFELOG, decoded.category)
        assertEquals(2.toByte(), decoded.id)
        assertEquals(4096, decoded.totalLength)
    }

    @Test
    fun sectorAccumulator_verifiesCrcBeforeInvertingPayloadBytes() {
        val originalLifelogSample = byteArrayOf(0x10, 0x20, 0x30, 0x40, 0x55, 0xAA.toByte())
        val wireInvertedPayload = ByteArray(originalLifelogSample.size) { i -> originalLifelogSample[i].inv() }
        val expectedCrc = deterministicSumCrc.crc(wireInvertedPayload.size, wireInvertedPayload)
        val wireBlock = wireInvertedPayload + byteArrayOf(
            (expectedCrc and 0xFF).toByte(),
            ((expectedCrc ushr 8) and 0xFF).toByte()
        )

        val accumulator = LifelogProtocol.SectorAccumulator(
            expectedTotalLength = originalLifelogSample.size,
            crcCalculator = deterministicSumCrc
        )

        val firstPart = accumulator.onAirDataFragment(wireBlock.copyOfRange(0, 4))
        assertEquals(LifelogProtocol.SectorReceiveResult.NEED_MORE_DATA, firstPart)

        val secondPart = accumulator.onAirDataFragment(wireBlock.copyOfRange(4, wireBlock.size))
        assertEquals(LifelogProtocol.SectorReceiveResult.CRC_OK, secondPart)
        assertTrue(accumulator.isComplete)
        assertArrayEquals(originalLifelogSample, accumulator.decodedData())
    }

    @Test
    fun sectorAccumulator_rejectsCorruptedCrcBlock() {
        val originalSample = byteArrayOf(0x01, 0x02, 0x03, 0x04)
        val corruptedWireBlock = ByteArray(originalSample.size) { i -> originalSample[i].inv() } +
            byteArrayOf(0x00, 0x00)

        val accumulator = LifelogProtocol.SectorAccumulator(
            expectedTotalLength = originalSample.size,
            crcCalculator = deterministicSumCrc
        )

        val result = accumulator.onAirDataFragment(corruptedWireBlock)
        assertEquals(LifelogProtocol.SectorReceiveResult.CRC_NG, result)
    }

    @Test
    fun describeStartStateError_returnsActionableMessageForLowBusy() {
        val message = LifelogProtocol.describeStartStateError(LifelogProtocol.START_REASON_LOW_BUSY)
        assertEquals(
            "Часы заняты (код 4): выйдите на главный экран времени на часах и повторите через 5 сек",
            message
        )
    }
}
