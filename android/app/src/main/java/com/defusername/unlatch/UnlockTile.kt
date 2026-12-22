package com.defusername.unlatch

import android.annotation.SuppressLint
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.defusername.unlatch.core.ComputerState
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.unlock.PromptActivity

/** "Unlock computer" in Quick Settings: swipe down in any app, tap, touch the sensor. */
class UnlockTile : TileService() {
    override fun onTileAdded() { Settings(this).tileAdded = true }
    override fun onTileRemoved() { Settings(this).tileAdded = false }

    override fun onStartListening() {
        Settings(this).run { if (!tileAdded) tileAdded = true } // Added before this was kept.
        val status = ComputerState.summary(ComputerState.all.value.values)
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
