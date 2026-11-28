package com.cohelper.setup

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** QR codes for the family join link and the dashboard link, drawn with ZXing core. */
object QrCode {

    /** White border, in modules, that scanners need around the code. */
    const val QUIET_ZONE = 4

    private const val DARK = 0xFF000000.toInt()
    private const val LIGHT = 0xFFFFFFFF.toInt()

    /** One cell per module, quiet zone included. Pure ZXing, so it is unit-tested on the JVM. */
    fun matrix(text: String): BitMatrix = QRCodeWriter().encode(
        text,
        BarcodeFormat.QR_CODE,
        0,
        0,
        mapOf<EncodeHintType, Any>(
            EncodeHintType.MARGIN to QUIET_ZONE,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        ),
    )

    /**
     * Black on white, about [sizePx] square. Each module is a whole number of pixels, so the code stays
     * sharp; draw it with FilterQuality.None when scaling it further.
     */
    fun bitmap(text: String, sizePx: Int): Bitmap {
        val m = matrix(text)
        val scale = maxOf(1, sizePx / m.width)
        val size = m.width * scale
        val pixels = IntArray(size * size) { i -> if (m.get((i % size) / scale, (i / size) / scale)) DARK else LIGHT }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }
}
