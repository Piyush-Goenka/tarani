package com.cohelper.setup

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QrCodeTest {

    /** Reads a matrix back with ZXing's own decoder, the way a phone camera would. */
    private fun decode(m: BitMatrix, scale: Int = 4): String {
        val size = m.width * scale
        val pixels = IntArray(size * size) { i ->
            if (m.get((i % size) / scale, (i / size) / scale)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(size, size, pixels)))).text
    }

    @Test
    fun joinLinkRoundTrips() {
        val link = "cohelper://join?code=K7M4QX"
        val m = QrCode.matrix(link)
        assertEquals(m.width, m.height)
        assertTrue(m.width >= 21 + 2 * QrCode.QUIET_ZONE, "a version 1 code plus the quiet zone at least")
        assertEquals(link, decode(m))
    }

    @Test
    fun dashboardUrlRoundTrips() {
        val url = "https://example.com/dashboard/?key=example-view-key-00000"
        assertEquals(url, decode(QrCode.matrix(url)))
    }
}
