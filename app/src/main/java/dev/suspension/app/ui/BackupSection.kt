package dev.suspension.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.suspension.app.R
import dev.suspension.app.care.CareFormat
import dev.suspension.app.ui.components.ConfirmDialog
import dev.suspension.app.ui.theme.AppTheme
import java.time.LocalDate

/** Backup file through the system's file dialog: the rider chooses the place, no permission needed. */
@Composable
fun BackupSection(model: BasicsViewModel) {
    val resolver = LocalContext.current.contentResolver
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) model.export(resolver, uri)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) model.read(resolver, uri)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.backup_body), style = AppTheme.type.body, color = AppTheme.colors.ink)
        ApplyButton(stringResource(R.string.backup_export)) { export.launch("fahrwerk-${LocalDate.now()}.json") }
        // Some file apps don't know the type of a .json file, so every file can be picked; the content is checked.
        ApplyButton(stringResource(R.string.backup_import)) { import.launch(arrayOf("*/*")) }
    }
    val pending by model.pendingImport.collectAsState()
    pending?.let { backup ->
        ConfirmDialog(
            text = pluralStringResource(R.plurals.backup_import_confirm, backup.bikeCount, CareFormat.date(backup.createdOn), backup.bikeCount),
            confirmLabel = stringResource(R.string.backup_import_action),
            onConfirm = model::confirmImport,
            onDismiss = model::cancelImport,
        )
    }
}
