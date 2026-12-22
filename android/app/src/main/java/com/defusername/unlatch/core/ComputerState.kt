package com.defusername.unlatch.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** How one computer is doing right now. */
data class ComputerState(
    val status: Status,
    /** Why its last unlock failed. */
    val problem: Problem? = null,
    /** The version of Unlatch on it. Null if not connected, or if it did not say. */
    val version: String? = null,
    /** This phone is connected to it as a keyboard. */
    val hasKeyboard: Boolean = false,
) {
    companion object {
        /** By [Computer.id]. Empty while Unlatch is off. */
        val all = MutableStateFlow<Map<String, ComputerState>>(emptyMap())

        val OFF = ComputerState(Status.OFF)

        fun remove(id: String) = all.update { it - id }

        fun clearProblem(id: String) = all.update { all ->
            val state = all[id] ?: return@update all
            all + (id to state.copy(problem = null))
        }

        /** The one status to show where there is room for only one. */
        fun summary(states: Collection<ComputerState>): Status =
            states.map { it.status }.minByOrNull(Status.MOST_USEFUL_FIRST::indexOf) ?: Status.OFF

        /** What to call the state of all [computers]. Says which one is locked, unless there is only one. */
        fun title(computers: List<Computer>, states: Map<String, ComputerState>): String {
            val status = summary(states.values)
            if (computers.size < 2 || status != Status.LOCKED) return status.title
            val locked = computers.filter { states[it.id]?.status == Status.LOCKED }
            return locked.singleOrNull()?.let { "${it.name ?: "Computer"} is locked" } ?: "${locked.size} computers locked"
        }

        /** The computer to show first: the one that a tap would unlock, or else the one with the most useful status. */
        fun front(states: Map<String, ComputerState>, last: String?): String? = toUnlock(states, last)
            ?: states.entries.minWithOrNull(compareBy({ Status.MOST_USEFUL_FIRST.indexOf(it.value.status) }, { !it.value.hasKeyboard }))?.key

        /**
         * Which computer a tap on Unlatch means: the locked one that has the keyboard, or else the one
         * unlocked [last]. Null if none is locked, or if one is being unlocked already.
         */
        fun toUnlock(states: Map<String, ComputerState>, last: String?): String? {
            if (states.values.any { it.status == Status.UNLOCKING }) return null
            val locked = states.filterValues { it.status == Status.LOCKED }
            return locked.entries.firstOrNull { it.value.hasKeyboard }?.key ?: last.takeIf { it in locked } ?: locked.keys.firstOrNull()
        }
    }
}
