package dev.suspension.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import dev.suspension.app.data.RowValues
import dev.suspension.app.ui.components.RotationLabel
import dev.suspension.app.ui.format.currentLocale
import dev.suspension.app.ui.format.formatStepValue
import dev.suspension.app.ui.theme.AppTheme

@Composable
fun DiagnoseScreen(listState: LazyListState, state: BikeState, onEdit: (rowId: String, edit: Edit?) -> Unit) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    var query by rememberSaveable { mutableStateOf("") }
    // Keyed by symptom, so an open card stays open when the bike (and with it the wording) changes.
    var expandedIds by rememberSaveable(stateSaver = listSaver<Set<Int>, Int>(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf(emptySet()) }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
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

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            items(filtered, key = { it.entry.symptomResId }) { resolvedEntry ->
                DiagnoseCard(
                    resolved = resolvedEntry,
                    expanded = resolvedEntry.entry.symptomResId in expandedIds,
                    onToggle = {
                        val id = resolvedEntry.entry.symptomResId
                        expandedIds = if (id in expandedIds) expandedIds - id else expandedIds + id
                    },
                    suggestions = DiagnoseData.suggestions(resolvedEntry.entry, state.groups, state.edits),
                    vorlageName = state.vorlage.label(),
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
    vorlageName: String,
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
                suggestions.forEach { Suggestion(it, onEdit) }
                if (suggestions.any { it.proposed != null }) {
                    Text(
                        text = stringResource(R.string.diag_apply_note, vorlageName),
                        style = type.rowHint,
                        color = colors.dim,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

/** Where the dial stands in the selected Vorlage, the next value to try, and a button that sets it. */
@Composable
private fun Suggestion(suggestion: DiagnoseSuggestion, onEdit: (rowId: String, edit: Edit?) -> Unit) {
    val row = suggestion.row
    val locale = currentLocale()
    val unit = row.unitResId?.let { " " + stringResource(it) }.orEmpty()
    fun text(value: Double) = formatStepValue(value, row.step, locale) + unit
    val component = when (suggestion.component) {
        ComponentKind.FORK -> stringResource(R.string.prefix_gabel)
        ComponentKind.SHOCK -> stringResource(R.string.prefix_daempfer)
        null -> stringResource(R.string.prefix_tire)
    }
    val name = "$component ${stringResource(row.labelResId)}"
    val proposed = suggestion.proposed
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
        Text(
            text = if (proposed == null) stringResource(R.string.diag_at_end, name, text(suggestion.current))
            else stringResource(R.string.diag_try, name, text(suggestion.current), text(proposed)),
            style = AppTheme.type.body,
            color = AppTheme.colors.ink,
        )
        if (proposed != null) {
            ApplyButton(stringResource(R.string.diag_apply, "$name ${text(proposed)}")) { onEdit(row.id, RowValues.editFor(row, proposed)) }
        }
    }
}
