package com.defusername.unlatch.core

import kotlinx.coroutines.flow.MutableStateFlow

/** Whether a link code that was just entered is the one the computer shows. It is saved only when it is [RIGHT]. */
enum class LinkTest {
    NONE, CHECKING, RIGHT, WRONG, NO_ANSWER,

    /** The code is right, but this phone could not keep it. */
    NOT_SAVED;

    companion object {
        val current = MutableStateFlow(NONE)
    }
}
