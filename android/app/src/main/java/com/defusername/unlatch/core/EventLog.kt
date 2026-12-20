package com.defusername.unlatch.core

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Recent events, newest last, kept on disk. Never put a password or link code in here. */
object EventLog {
    data class Event(val time: String, val text: String)

    private const val MAX_LINES = 200
    private const val SEPARATOR = '\t'
    private val stamp = DateTimeFormatter.ofPattern("d MMM HH:mm:ss")
    private val state = MutableStateFlow<List<Event>>(emptyList())
    private var file: File? = null

    val events: StateFlow<List<Event>> = state

    @Synchronized
    fun open(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "events.log")
        file = f
        if (f.exists()) {
            state.value = f.readLines().takeLast(MAX_LINES)
                .map { Event(it.substringBefore(SEPARATOR), it.substringAfter(SEPARATOR)) }
        }
    }

    @Synchronized
    fun add(text: String) {
        state.value = (state.value + Event(LocalDateTime.now().format(stamp), text)).takeLast(MAX_LINES)
        file?.writeText(state.value.joinToString("\n", postfix = "\n") { "${it.time}$SEPARATOR${it.text}" })
    }
}
