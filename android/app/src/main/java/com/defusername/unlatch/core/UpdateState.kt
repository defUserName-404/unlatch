package com.defusername.unlatch.core

/** What the updater is doing, for the screens. [version] is the new one, once it is known. */
data class UpdateState(val step: Step, val version: String? = null) {
    enum class Step { IDLE, DEVELOPMENT, CHECKING, DOWNLOADING, READY, INSTALLING, NEWEST, CHECK_FAILED, INSTALL_FAILED }

    val busy get() = step == Step.CHECKING || step == Step.DOWNLOADING || step == Step.INSTALLING
}
