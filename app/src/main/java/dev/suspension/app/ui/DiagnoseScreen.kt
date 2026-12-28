package dev.suspension.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.suspension.app.R
import dev.suspension.app.data.BikeState
import dev.suspension.app.data.ComponentKind
import dev.suspension.app.data.DiagnoseData
import dev.suspension.app.data.DiagnoseEntry
import dev.suspension.app.data.DiagnoseSuggestion
import dev.suspension.app.data.Edit
import dev.suspension.app.data.RotationDirection
import dev.suspension.app.data.RowSpec
import dev.suspension.app.data.RowValues
import dev.suspension.app.ui.components.RotationLabel
import dev.suspension.app.ui.format.currentLocale
import dev.suspension.app.ui.format.formatStepValue
import dev.suspension.app.ui.theme.AppTheme

/** Symptoms and what to change, opened from Setup: values and advice belong to the Vorlage selected there. */
@Composable
fun DiagnoseOverlay(state: BikeState, onEdit: (rowId: String, edit: Edit?) -> Unit, onDismiss: () -> Unit) {
    PickerScaffold(
        title = stringResource(R.string.title_with_vorlage, stringResource(R.string.diagnose_title), state.vorlage.label()),
        onDismiss = onDismiss,
    ) { DiagnoseList(state, onEdit) }
}

@Composable
private fun DiagnoseList(state: BikeState, onEdit: (rowId: String, edit: Edit?) -> Unit) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    var query by rememberSaveable { mutableStateOf("") }
    // Keyed by symptom, so an open card stays open when the bike (and with it the wording) changes.
    var expandedIds by rememberSaveable(stateSaver = listSaver<Set<Int>, Int>(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf(emptySet()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.hit)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.diagnose_search_placeholder),
                    style = type.body,
                    color = colors.dim,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                textStyle = TextStyle(color = colors.ink, fontSize = type.body.fontSize, fontFamily = type.body.fontFamily),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.ink),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Only what fits the selected bike: no motor advice without a motor, no HSC advice without an HSC dial.
        val resolved = DiagnoseData.forBike(state.traits, state.rows).map { entry ->
            ResolvedEntry(entry, stringResource(entry.symptomResId), stringResource(entry.actionResId), stringResource(entry.explanationResId))
        }
        val q = query.trim().lowercase()
        val filtered = remember(q, resolved) {
            if (q.isEmpty()) {
                resolved
            } else {
                resolved.filter { it.symptom.lowercase().contains(q) || it.action.lowercase().contains(q) }
            }
        }

        filtered.forEach { resolvedEntry ->
            val id = resolvedEntry.entry.symptomResId
            key(id) {
                DiagnoseCard(
                    resolved = resolvedEntry,
                    expanded = id in expandedIds,
                    onToggle = { expandedIds = if (id in expandedIds) expandedIds - id else expandedIds + id },
                    suggestions = DiagnoseData.suggestions(resolvedEntry.entry, state.groups, state.edits, state.profileEdits),
                    state = state,
                    onEdit = onEdit,
                )
            }
        }
    }
}

private data class ResolvedEntry(val entry: DiagnoseEntry, val symptom: String, val action: String, val explanation: String)

@Composable
private fun DiagnoseCard(
    resolved: ResolvedEntry,
    expanded: Boolean,
    onToggle: () -> Unit,
    suggestions: List<DiagnoseSuggestion>,
    state: BikeState,
    onEdit: (rowId: String, edit: Edit?) -> Unit,
) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    val (entry, symptom, action, explanation) = resolved

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface)
            .clickable(onClickLabel = symptom, onClick = onToggle)
            .height(IntrinsicSize.Min),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(entry.stripe.color(colors)))
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(text = symptom, style = type.rowLabel, color = colors.ink)
            // Closed, the card already says where the rider stands and what to try.
            if (!expanded) {
                suggestions.forEach { s ->
                    val name = rowName(s.row, s.component)
                    Text(
                        text = if (s.proposed == null) stringResource(R.string.diag_at_end, name, s.row.format(s.current))
                        else stringResource(R.string.diag_summary, name, s.row.format(s.current), s.row.format(s.proposed)),
                        style = type.rowHint,
                        color = colors.dim,
                    )
                }
            }
            if (expanded) {
                Text(text = action, style = type.rowLabel, color = colors.ink, modifier = Modifier.padding(top = 6.dp))
                Text(text = explanation, style = type.body, color = colors.dim, modifier = Modifier.padding(top = 2.dp))
                entry.direction?.let { direction ->
                    val chipText = stringResource(
                        if (direction == RotationDirection.CLOCKWISE) R.string.diag_direction_clockwise else R.string.diag_direction_counter_clockwise,
                    )
                    RotationLabel(
                        direction = direction,
                        text = chipText,
                        modifier = Modifier.padding(top = 6.dp),
                        iconSize = 16.dp,
                        iconTint = colors.dim,
                        textStyle = type.rowHint,
                        textColor = colors.dim,
                    )
                }
                DiagnoseData.readings(entry, state.groups).forEach { (row, component) ->
                    row.valueText(state)?.let { value ->
                        Text(
                            text = stringResource(R.string.diag_reading, rowName(row, component), value),
                            style = type.body,
                            color = colors.ink,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                suggestions.forEach { Suggestion(it, state.vorlage.label(), onEdit) }
                if (suggestions.any { it.proposed != null }) {
                    Text(
                        text = stringResource(R.string.diag_apply_note, state.vorlage.label()),
                        style = type.rowHint,
                        color = colors.dim,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

/** "Gabel LSC", "Reifen Hinten"; frame parts are named by their row alone. */
@Composable
private fun rowName(row: RowSpec, component: ComponentKind?): String {
    val label = stringResource(row.labelResId)
    val prefix = when {
        component == ComponentKind.FORK -> R.string.prefix_gabel
        component == ComponentKind.SHOCK -> R.string.prefix_daempfer
        row.id == "t_f" || row.id == "t_r" -> R.string.prefix_tire
        else -> return label
    }
    return "${stringResource(prefix)} $label"
}

@Composable
private fun RowSpec.Stepper.format(value: Double): String =
    formatStepValue(value, step, currentLocale()) + unitResId?.let { " " + stringResource(it) }.orEmpty()

/** Where the dial stands in the selected Vorlage, its riding profile's value, the next value to try, and a button that sets it. */
@Composable
private fun Suggestion(suggestion: DiagnoseSuggestion, vorlageName: String, onEdit: (rowId: String, edit: Edit?) -> Unit) {
    val (row, component, current, proposed, profileValue) = suggestion
    val name = rowName(row, component)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
        Text(
            text = if (proposed == null) stringResource(R.string.diag_at_end, name, row.format(current))
            else stringResource(R.string.diag_try, name, row.format(current), row.format(proposed)),
            style = AppTheme.type.body,
            color = AppTheme.colors.ink,
        )
        if (profileValue != null && profileValue != current) {
            Text(
                text = stringResource(R.string.diag_profile_value, vorlageName, row.format(profileValue)),
                style = AppTheme.type.rowHint,
                color = AppTheme.colors.dim,
            )
        }
        if (proposed != null) {
            ApplyButton(stringResource(R.string.diag_apply, "$name ${row.format(proposed)}")) { onEdit(row.id, RowValues.editFor(row, proposed)) }
        }
    }
}
