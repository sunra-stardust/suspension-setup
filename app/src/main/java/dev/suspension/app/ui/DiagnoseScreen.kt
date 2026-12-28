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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import dev.suspension.app.data.DiagnoseReading
import dev.suspension.app.data.DiagnoseSuggestion
import dev.suspension.app.data.Edit
import dev.suspension.app.data.RotationDirection
import dev.suspension.app.data.RowSpec
import dev.suspension.app.data.RowValues
import dev.suspension.app.data.Vorlage
import dev.suspension.app.ui.components.RotationLabel
import dev.suspension.app.ui.components.SameSpace
import dev.suspension.app.ui.components.SectionChips
import dev.suspension.app.ui.format.currentLocale
import dev.suspension.app.ui.format.formatStepValue
import dev.suspension.app.ui.theme.AppTheme

/**
 * Symptoms and what to change, opened from Setup: values and advice belong to the selected Vorlage. It can be
 * switched here; every card keeps its place and size then, so the values can be compared ([SameSpace]).
 */
@Composable
fun DiagnoseOverlay(
    state: BikeState,
    otherStates: List<BikeState>,
    onVorlageSelected: (Vorlage) -> Unit,
    onEdit: (rowId: String, edit: Edit?) -> Unit,
    onDismiss: () -> Unit,
) {
    val vorlagen = state.garage.vorlagen
    val tabs = rememberLazyListState(vorlagen.indexOfFirst { it.id == state.vorlage.id }.coerceAtLeast(0))
    PickerScaffold(
        title = stringResource(R.string.diagnose_title),
        onDismiss = onDismiss,
        header = {
            SectionChips(
                sectionIds = vorlagen.map { it.id },
                selectedId = state.vorlage.id,
                labelFor = { id -> vorlagen.first { it.id == id }.label() },
                onSelect = { id -> onVorlageSelected(vorlagen.first { it.id == id }) },
                listState = tabs,
            )
        },
    ) { DiagnoseList(state, otherStates, onEdit) }
}

@Composable
private fun DiagnoseList(state: BikeState, otherStates: List<BikeState>, onEdit: (rowId: String, edit: Edit?) -> Unit) {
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
                    state = state,
                    otherStates = otherStates,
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
    state: BikeState,
    otherStates: List<BikeState>,
    onEdit: (rowId: String, edit: Edit?) -> Unit,
) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    val (entry, symptom, action, explanation) = resolved
    val suggestions = state.suggestions(entry)
    val otherSuggestions = otherStates.map { it.suggestions(entry) }
    fun DiagnoseSuggestion.inOthers() = otherSuggestions.mapNotNull { list -> list.firstOrNull { it.row.id == row.id } }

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
                suggestions.forEach { suggestion ->
                    SameSpace(suggestion, suggestion.inOthers()) { Text(text = it.summary(), style = type.rowHint, color = colors.dim) }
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
                val otherReadings = otherStates.map { other -> other to DiagnoseData.readings(entry, other.groups) }
                DiagnoseData.readings(entry, state.groups).forEach { reading ->
                    val others = otherReadings.mapNotNull { (other, list) -> list.firstOrNull { it.row.id == reading.row.id }?.text(other) }
                    SameSpace(reading.text(state).orEmpty(), others, modifier = Modifier.padding(top = 6.dp)) {
                        Text(text = it, style = type.body, color = colors.ink)
                    }
                }
                suggestions.forEach { suggestion ->
                    Suggestion(suggestion, state.vorlage.label(), suggestion.inOthers(), otherStates.map { it.vorlage.label() }, onEdit)
                }
                OptionalLine(
                    current = state.vorlage.label().takeIf { suggestions.any { it.proposed != null } },
                    others = otherStates.mapIndexed { i, other -> other.vorlage.label().takeIf { otherSuggestions[i].any { it.proposed != null } } },
                    modifier = Modifier.padding(top = 6.dp),
                ) { Text(text = stringResource(R.string.diag_apply_note, it), style = type.rowHint, color = colors.dim) }
            }
        }
    }
}

private fun BikeState.suggestions(entry: DiagnoseEntry) = DiagnoseData.suggestions(entry, groups, edits, profileEdits)

@Composable
private fun DiagnoseReading.text(state: BikeState): String? =
    row.valueText(state)?.let { stringResource(R.string.diag_reading, rowName(row, component), it) }

@Composable
private fun DiagnoseSuggestion.summary(): String {
    val name = rowName(row, component)
    return if (proposed == null) stringResource(R.string.diag_at_end, name, row.format(current))
    else stringResource(R.string.diag_summary, name, row.format(current), row.format(proposed))
}

/** A line only some Vorlagen have: its place stays empty in the others, and there is none if no Vorlage has it. */
@Composable
private fun <T : Any> OptionalLine(current: T?, others: List<T?>, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    if (current != null || others.any { it != null }) SameSpace(current, others, modifier) { if (it != null) content(it) }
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
private fun Suggestion(
    suggestion: DiagnoseSuggestion,
    vorlageName: String,
    others: List<DiagnoseSuggestion>,
    otherNames: List<String>,
    onEdit: (rowId: String, edit: Edit?) -> Unit,
) {
    val row = suggestion.row
    val name = rowName(row, suggestion.component)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
        SameSpace(suggestion, others) {
            Text(
                text = if (it.proposed == null) stringResource(R.string.diag_at_end, name, row.format(it.current))
                else stringResource(R.string.diag_try, name, row.format(it.current), row.format(it.proposed)),
                style = AppTheme.type.body,
                color = AppTheme.colors.ink,
            )
        }
        OptionalLine(suggestion.profileLine(vorlageName), others.zip(otherNames) { other, otherName -> other.profileLine(otherName) }) {
            Text(text = it, style = AppTheme.type.rowHint, color = AppTheme.colors.dim)
        }
        OptionalLine(suggestion.proposed, others.map { it.proposed }) { proposed ->
            ApplyButton(stringResource(R.string.diag_apply, "$name ${row.format(proposed)}")) { onEdit(row.id, RowValues.editFor(row, proposed)) }
        }
    }
}

@Composable
private fun DiagnoseSuggestion.profileLine(vorlageName: String): String? =
    profileValue?.takeIf { it != current }?.let { stringResource(R.string.diag_profile_value, vorlageName, row.format(it)) }
