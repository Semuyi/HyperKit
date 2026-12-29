package io.github.semuyi.hyperkit.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import io.github.libxposed.service.XposedService
import kotlinx.coroutines.*
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun BackupScreen(
    local: ModuleSettings,
    settings: Settings,
    service: XposedService?,
    back: () -> Unit,
    reload: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val session = remember(local, settings, service) { BackupSession(context, local, settings.prefs, service) }
    val scope = rememberCoroutineScope()
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by remember(session) { mutableStateOf<Pair<String, Review>?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun message(id: Int, vararg values: Any) {
        Toast.makeText(context, resources.getString(id, *values), Toast.LENGTH_SHORT).show()
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val bytes = session.export().toByteArray()
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                }
                message(R.string.backup_saved)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                message(R.string.backup_failed)
            } finally {
                busy = false
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) source = uri.toString()
    }

    LaunchedEffect(source, session) {
        val uri = source?.let(Uri::parse) ?: return@LaunchedEffect
        busy = true
        try {
            pending = withContext(Dispatchers.IO) {
                val text = checkNotNull(context.contentResolver.openInputStream(uri)).use(::readBackup)
                text to session.preview(text)
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            source = null
            message(R.string.backup_invalid)
        } finally {
            busy = false
        }
    }

    fun discard() {
        pending = null
        source = null
    }

    fun apply() {
        val (text, review) = pending ?: return
        if (busy || review.changes.isEmpty()) return
        busy = true
        scope.launch {
            try {
                val current = withContext(Dispatchers.IO) { session.preview(text) }
                if (current != review) {
                    pending = text to current
                    message(R.string.backup_refresh)
                    return@launch
                }
                withContext(NonCancellable) {
                    withContext(Dispatchers.IO) { session.writeRemote(review) }
                    discard()
                    session.writeLocal(review)
                    reload()
                    message(R.string.backup_applied, review.changes.size)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                message(R.string.backup_failed)
            } finally {
                busy = false
            }
        }
    }

    PreferenceScreen(stringResource(R.string.backup), back) {
        Section(stringResource(R.string.backup_name), 0.dp) {
            if (!settings.available) BasicComponent(title = stringResource(R.string.backup_unavailable))
            ArrowPreference(
                title = stringResource(R.string.backup_save), modifier = searchAnchor(R.string.backup_save),
                enabled = !busy && pending == null, onClick = { save.launch("HyperKit.json") },
            )
            ArrowPreference(
                title = stringResource(R.string.backup_open), modifier = searchAnchor(R.string.backup_open),
                enabled = !busy && pending == null,
                onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            )
        }
        if (busy) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(20.dp))
        val review = pending?.second ?: return@PreferenceScreen
        if (review.scopes.isNotEmpty() || review.packages.isNotEmpty() || review.unsupported > 0) {
            Section(stringResource(R.string.backup_skips)) {
                if (review.scopes.isNotEmpty()) BasicComponent(
                    title = stringResource(R.string.backup_scopes),
                    summary = review.scopes.joinToString { name ->
                        when (name) {
                            Config.SYSTEM_UI_PACKAGE -> resources.getString(R.string.system_ui)
                            Config.BARRAGE_PACKAGE -> resources.getString(R.string.barrage)
                            "system" -> resources.getString(R.string.gesture_framework)
                            else -> name
                        }
                    },
                )
                if (review.packages.isNotEmpty()) BasicComponent(
                    title = stringResource(R.string.backup_packages), summary = review.packages.joinToString(),
                )
                if (review.unsupported > 0) BasicComponent(
                    title = stringResource(R.string.backup_obsolete), summary = review.unsupported.toString(),
                )
            }
        }
        Section(stringResource(R.string.backup_compare, review.changes.size)) {
            if (review.changes.isEmpty()) BasicComponent(title = stringResource(R.string.backup_same))
            for ((feature, before, after) in review.changes) {
                BasicComponent(
                    title = stringResource(feature.title),
                    summary = "${feature.describe(before, resources)} → ${feature.describe(after, resources)}",
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(stringResource(R.string.cancel), ::discard, Modifier.weight(1f), enabled = !busy)
            if (review.changes.isNotEmpty()) TextButton(
                stringResource(R.string.backup_apply), ::apply, Modifier.weight(1f), enabled = !busy,
                colors = ButtonDefaults.textButtonColors(
                    color = MiuixTheme.colorScheme.primary,
                    textColor = MiuixTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}
