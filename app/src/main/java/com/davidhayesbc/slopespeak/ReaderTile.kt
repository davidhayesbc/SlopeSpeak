package com.davidhayesbc.slopespeak

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Active sessions stop immediately; starting requires visible device selection and consent. */
class ReaderTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }
    private fun refresh() {
        qsTile?.let {
            it.state = if (Build.VERSION.SDK_INT < 36) Tile.STATE_UNAVAILABLE else if (ReaderState.armed) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            it.label = if (ReaderState.armed) "Stop SlopeSpeak" else "Open SlopeSpeak"
            it.updateTile()
        }
    }
    override fun onClick() {
        super.onClick()
        if (Build.VERSION.SDK_INT < 36) return
        if (ReaderState.armed) ReaderState.stop?.invoke("Reader stopped from Quick Settings")
        else {
            val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            run {
                startActivityAndCollapse(PendingIntent.getActivity(this, 8, open,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
        }
        refresh()
    }
}
