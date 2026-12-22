package com.defusername.unlatch.ui.setup

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrReaderTest {
    private val text = "unlatch:ABCDEFGHJKLMNPQR"
    private val width = 640
    private val height = 480

    /** A camera-like picture: the code off-center and gray, rows padded, the last row not padded. */
    private fun picture(stride: Int, sideways: Boolean = false): ByteArray {
        val qr = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 240, 240)
        return ByteArray(stride * (height - 1) + width) { i ->
            val x = i % stride - 310
            val y = i / stride - 90
            val dark = x in 0..239 && y in 0..239 && (if (sideways) qr[y, 239 - x] else qr[x, y])
            (if (dark) 50 else 190).toByte()
        }
    }

    @Test fun readsPlainAndPaddedPictures() {
        for (stride in listOf(width, width + 32)) assertEquals(text, QrReader.read(picture(stride), stride, width, height))
    }

    @Test fun readsACodeTurnedSideways() =
        assertEquals(text, QrReader.read(picture(width, sideways = true), width, width, height))

    /** Linux draws its QR code without a library. The same picture is checked in linux/tests/test_core.py. */
    @Test fun readsTheLinuxPicture() {
        val rows = File("../../linux/tests/link-code.txt").readLines()
        val picture = ByteArray(width * height) { i ->
            val x = (i % width - 200) / 8
            val y = (i / width - 100) / 8
            (if (i % width >= 200 && i / width >= 100 && rows.getOrNull(y)?.getOrNull(x) == '#') 50 else 190).toByte()
        }
        assertEquals(text, QrReader.read(picture, width, width, height))
    }

    @Test fun findsNothingInAnEmptyPicture() {
        assertNull(QrReader.read(ByteArray(width * height), width, width, height))
        assertNull(QrReader.read(ByteArray(0), width, width, height))
    }
}
