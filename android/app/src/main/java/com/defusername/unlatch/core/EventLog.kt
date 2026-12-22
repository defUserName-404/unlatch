package com.defusername.unlatch.core

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What an event is about. Each event has exactly one type: a failed unlock is a [PROBLEM]. Saved by name, so do not rename. */
enum class EventType(val label: String, val filterLabel: String, val none: String) {
    UNLOCK("Unlock", "Unlocks", "No unlocks."),
    PROBLEM("Problem", "Problems", "No problems."),
    CONNECTION("Connection", "Connection", "Nothing about the connection."),
    APP("App", "App", "Nothing about the app."),
}

/** Recent events, newest last, kept on disk. Never put a password or link code in here. */
object EventLog {
    /** The [type] is null for an event saved by a version that had no types. */
    data class Event(val time: String, val text: String, val type: EventType?)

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
                .map(::read)
        }
    }

    @Synchronized
    fun add(type: EventType, text: String) {
        state.value = (state.value + Event(LocalDateTime.now().format(stamp), text, type)).takeLast(MAX_LINES)
        file?.writeText(state.value.joinToString("\n", postfix = "\n") { write(it) })
    }

    internal fun write(event: Event) = listOfNotNull(event.time, event.type?.name, event.text).joinToString("$SEPARATOR")

    internal fun read(line: String): Event {
        val time = line.substringBefore(SEPARATOR)
        val rest = line.substringAfter(SEPARATOR)
        val type = EventType.entries.find { rest.startsWith("${it.name}$SEPARATOR") }
        return Event(time, if (type == null) rest else rest.substringAfter(SEPARATOR), type)
    }
}
