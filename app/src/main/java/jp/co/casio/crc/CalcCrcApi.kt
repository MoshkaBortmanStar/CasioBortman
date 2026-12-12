package jp.co.casio.crc

/**
 * JNI bridge to Casio's native libcrc_api.so.
 * Package name, class name, and native method name must remain exact so the runtime links
 * against symbol `Java_jp_co_casio_crc_CalcCrcApi_nCrc`.
 */
object CalcCrcApi {
    private val isNativeLoaded: Boolean by lazy {
        try {
            System.loadLibrary("crc_api")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    @JvmStatic
    private external fun nCrc(length: Int, data: ByteArray): Int

    @JvmStatic
    fun crc(length: Int, data: ByteArray): Int {
        check(isNativeLoaded) {
            "Native library libcrc_api.so could not be loaded on this ABI"
        }
        return nCrc(length, data)
    }
}
