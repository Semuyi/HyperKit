package io.github.semuyi.hyperkit.tiles

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.content.edit
import io.github.semuyi.hyperkit.App
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.TileAction

internal class FiveGTile : ControlTile(TileAction.FIVE_G, R.string.tile_five_g)
internal class SunlightTile : ControlTile(TileAction.SUNLIGHT, R.string.tile_sunlight)

internal abstract class ControlTile(
    private val action: TileAction,
    private val title: Int,
) : TileService() {
    private val main = Handler(Looper.getMainLooper())
    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) = refresh()
    }
    private var registered = false

    override fun onStartListening() {
        super.onStartListening()
        if (!registered) {
            registered = runCatching {
                val uri = when (action) {
                    TileAction.FIVE_G -> Settings.Global.getUriFor(action.setting)
                    TileAction.SUNLIGHT -> Settings.System.getUriFor(action.setting)
                }
                contentResolver.registerContentObserver(uri, false, observer)
                true
            }.getOrDefault(false)
        }
        refresh()
    }

    override fun onStopListening() {
        stopObserver()
        super.onStopListening()
    }

    override fun onDestroy() {
        stopObserver()
        super.onDestroy()
    }

    private fun stopObserver() {
        main.removeCallbacksAndMessages(null)
        if (registered) {
            registered = false
            try {
                contentResolver.unregisterContentObserver(observer)
            } catch (_: RuntimeException) {
                // A tile may be destroyed after its settings provider disconnects.
            }
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::requestChange) else requestChange()
    }

    private fun current(): Boolean? = runCatching {
        when (action) {
            TileAction.FIVE_G -> Settings.Global.getInt(contentResolver, action.setting)
            TileAction.SUNLIGHT -> Settings.System.getInt(contentResolver, action.setting)
        } != 0
    }.getOrNull()

    private fun refresh() {
        val tile = qsTile ?: return
        tile.label = getString(title)
        tile.contentDescription = tile.label
        tile.state = when (current()) {
            true -> Tile.STATE_ACTIVE
            false -> Tile.STATE_INACTIVE
            null -> Tile.STATE_UNAVAILABLE
        }
        tile.updateTile()
    }

    private fun requestChange() {
        val desired = current()?.not() ?: return
        runCatching {
            val prefs = checkNotNull(App.xposed).getRemotePreferences(Config.GROUP)
            prefs.edit { putLong(action.request, action.encode(desired, SystemClock.elapsedRealtime())) }
        }.onFailure {
            Toast.makeText(this, R.string.tile_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        main.postDelayed({
            refresh()
            if (current() != desired) Toast.makeText(this, R.string.tile_unavailable, Toast.LENGTH_SHORT).show()
        }, 2_500L)
    }
}
