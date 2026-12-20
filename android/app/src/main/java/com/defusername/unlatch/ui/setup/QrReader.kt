package com.defusername.unlatch.ui.setup

import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/** Finds a QR code in one camera picture, without any network or Google service. */
object QrReader {
    /** [gray] is one brightness byte per pixel. Rows may be padded up to [rowStride], except the last one. */
    fun read(gray: ByteArray, rowStride: Int, width: Int, height: Int): String? {
        val rows = minOf(height, gray.size / rowStride) // Drops an unpadded last row, which holds nothing useful.
        if (rows == 0) return null
        val source = PlanarYUVLuminanceSource(gray, rowStride, rows, 0, 0, width, rows, false)
        return try {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: ReaderException) {
            null
        }
    }
}
