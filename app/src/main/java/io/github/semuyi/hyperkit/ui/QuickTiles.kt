package io.github.semuyi.hyperkit.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.tiles.FiveGTile
import io.github.semuyi.hyperkit.tiles.StationTile
import io.github.semuyi.hyperkit.tiles.SunlightTile
import top.yukonga.miuix.kmp.preference.ArrowPreference

@Composable
internal fun QuickTiles() {
    val context = LocalContext.current
    Section(stringResource(R.string.quick_tiles)) {
        ArrowPreference(
            modifier = searchAnchor(R.string.tile_add_five_g),
            title = stringResource(R.string.tile_add_five_g),
            onClick = { context.addTile(FiveGTile::class.java, R.string.tile_five_g, R.drawable.ic_tile_five_g) },
        )
        ArrowPreference(
            modifier = searchAnchor(R.string.tile_add_sunlight),
            title = stringResource(R.string.tile_add_sunlight),
            onClick = { context.addTile(SunlightTile::class.java, R.string.tile_sunlight, R.drawable.ic_tile_sunlight) },
        )
        ArrowPreference(
            modifier = searchAnchor(R.string.tile_add_station),
            title = stringResource(R.string.tile_add_station),
            onClick = { context.addTile(StationTile::class.java, R.string.station, R.drawable.ic_tile_station) },
        )
    }
}

private fun Context.addTile(service: Class<out TileService>, label: Int, icon: Int) {
    fun message(id: Int) = Toast.makeText(this, id, Toast.LENGTH_SHORT).show()
    runCatching {
        checkNotNull(getSystemService(StatusBarManager::class.java)).requestAddTileService(
            ComponentName(this, service), getString(label), Icon.createWithResource(this, icon), mainExecutor,
        ) { result ->
            when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> message(R.string.tile_added)
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> message(R.string.tile_present)
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> Unit
                else -> message(R.string.tile_manual)
            }
        }
    }.onFailure { message(R.string.tile_manual) }
}
