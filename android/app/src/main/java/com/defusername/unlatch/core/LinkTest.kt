package com.defusername.unlatch.core

import kotlinx.coroutines.flow.MutableStateFlow

/** Whether a link code that was just entered is the one the Mac has. It is saved only when it is [RIGHT]. */
enum class LinkTest {
    NONE, CHECKING, RIGHT, WRONG, NO_ANSWER;

    companion object {
        val current = MutableStateFlow(NONE)
    }
}
