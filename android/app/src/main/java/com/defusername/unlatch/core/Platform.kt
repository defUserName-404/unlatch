package com.defusername.unlatch.core

import androidx.annotation.DrawableRes
import com.defusername.unlatch.R

/** What a computer runs. A Mac needs its password typed; Linux takes a signed message instead. */
enum class Platform(val label: String, @DrawableRes val icon: Int) {
    MAC("Mac", R.drawable.ic_mac),
    LINUX("Linux", R.drawable.ic_linux),
}
