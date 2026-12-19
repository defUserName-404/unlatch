package com.defusername.unlatch.bluetooth

/** USB HID keyboard reports: 1 modifier byte, 1 reserved byte, 6 key slots. US layout. */
object Keyboard {
    const val REPORT_ID = 1
    const val CAPS_LOCK_LED = 0x02
    private const val SHIFT = 0x02
    private const val COMMAND = 0x08
    val RELEASE = ByteArray(8)
    val ENTER = press(usage = 0x28)
    val BACKSPACE = press(usage = 0x2A)
    val SELECT_ALL = press(modifier = COMMAND, usage = 0x04)

    val DESCRIPTOR: ByteArray = intArrayOf(
        0x05, 0x01, 0x09, 0x06, 0xA1, 0x01, // Generic Desktop / Keyboard / Application
        0x85, REPORT_ID,
        0x05, 0x07, 0x19, 0xE0, 0x29, 0xE7, 0x15, 0x00, 0x25, 0x01,
        0x75, 0x01, 0x95, 0x08, 0x81, 0x02, // 8 modifier bits
        0x95, 0x01, 0x75, 0x08, 0x81, 0x01, // reserved byte
        0x05, 0x08, 0x19, 0x01, 0x29, 0x05, 0x95, 0x05, 0x75, 0x01, 0x91, 0x02, // 5 LEDs
        0x95, 0x01, 0x75, 0x03, 0x91, 0x01, // LED padding
        0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x15, 0x00, 0x25, 0x65,
        0x95, 0x06, 0x75, 0x08, 0x81, 0x00, // 6 key slots
        0xC0,
    ).map { it.toByte() }.toByteArray()

    private const val DIGIT_SHIFTED = "!@#$%^&*()"
    private const val DIGITS = "1234567890"
    private const val SYMBOLS = "-=[]\\;'`,./"
    private const val SYMBOLS_SHIFTED = "_+{}|:\"~<>?"
    private val SYMBOL_USAGES = intArrayOf(0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38)

    fun canType(c: Char): Boolean = reportFor(c) != null

    /** Null when the character is not on a US keyboard. */
    fun reportFor(c: Char): ByteArray? = when (c) {
        in 'a'..'z' -> press(usage = 0x04 + (c - 'a'))
        in 'A'..'Z' -> press(SHIFT, 0x04 + (c - 'A'))
        ' ' -> press(usage = 0x2C)
        in DIGITS -> press(usage = 0x1E + DIGITS.indexOf(c))
        in DIGIT_SHIFTED -> press(SHIFT, 0x1E + DIGIT_SHIFTED.indexOf(c))
        in SYMBOLS -> press(usage = SYMBOL_USAGES[SYMBOLS.indexOf(c)])
        in SYMBOLS_SHIFTED -> press(SHIFT, SYMBOL_USAGES[SYMBOLS_SHIFTED.indexOf(c)])
        else -> null
    }

    private fun press(modifier: Int = 0, usage: Int): ByteArray =
        ByteArray(8).also { it[0] = modifier.toByte(); it[2] = usage.toByte() }
}
