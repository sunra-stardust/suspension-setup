package dev.suspension.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.suspension.app.R
import dev.suspension.app.data.StorageProblem
import dev.suspension.app.ui.components.GroupCard
import dev.suspension.app.ui.theme.AppTheme

/** Top-of-app notice when the rider's data could not be saved or a file was damaged. */
@Composable
fun StorageNotice(problem: StorageProblem?, onRetry: () -> Unit, onDismiss: () -> Unit) {
    if (problem == null) return
    val text = when (problem) {
        StorageProblem.SAVE_FAILED -> R.string.storage_save_failed
        StorageProblem.RESTORED_LAST_START -> R.string.storage_restored
        StorageProblem.STARTED_OVER -> R.string.storage_started_over
    }
    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Assertive }) {
        GroupCard {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(text), style = AppTheme.type.rowLabel, color = AppTheme.colors.ink)
                if (problem == StorageProblem.SAVE_FAILED) {
                    ApplyButton(stringResource(R.string.storage_retry), onRetry)
                } else {
                    ApplyButton(stringResource(R.string.action_ok), onDismiss)
                }
            }
        }
    }
}
