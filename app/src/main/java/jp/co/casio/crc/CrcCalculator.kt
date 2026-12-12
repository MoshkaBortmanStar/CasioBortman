package jp.co.casio.crc

/**
 * Abstraction over Casio's sector CRC calculation so protocol logic can be unit-tested on JVM
 * without loading ARM64 `libcrc_api.so`.
 */
fun interface CrcCalculator {
    fun crc(length: Int, data: ByteArray): Int
}

class NativeCasioCrcCalculator : CrcCalculator {
    override fun crc(length: Int, data: ByteArray): Int = CalcCrcApi.crc(length, data)
}
