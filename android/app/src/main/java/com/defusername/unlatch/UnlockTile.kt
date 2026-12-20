package com.defusername.unlatch

import android.annotation.SuppressLint
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.unlock.PromptActivity

/** "Unlock Mac" in Quick Settings: swipe down in any app, tap, touch the sensor. */
class UnlockTile : TileService() {
    override fun onStartListening() {
        val status = Status.current.value
        qsTile?.apply {
            state = if (status == Status.LOCKED) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle = status.title
            updateTile()
        }
    }

    /** On a locked phone, Android asks to unlock the phone first. */
    override fun onClick() = if (isLocked) unlockAndRun(::openPrompt) else openPrompt()

    @SuppressLint("StartActivityAndCollapseDeprecated") // The replacement needs Android 14.
    @Suppress("DEPRECATION")
    private fun openPrompt() =
        startActivityAndCollapse(Intent(this, PromptActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
