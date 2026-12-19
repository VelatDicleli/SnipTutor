package com.kalemleciz.service

import android.annotation.SuppressLint
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile: toggles the Ask button with a single tap.
 * Also redirects the user to settings when the accessibility service is off.
 */
class FloatingControlTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated") // Intent overload is required below API 34.
    override fun onClick() {
        super.onClick()
        val service = StudyAccessibilityService.instance
        if (service == null) {
            // service is off: redirect to accessibility settings
            val intent = android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(
                    android.app.PendingIntent.getActivity(
                        this, 0, intent,
                        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }
        service.controller?.toggleButton()
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val service = StudyAccessibilityService.instance
        tile.state = when {
            service?.controller?.userWantsButton == true -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }
}
