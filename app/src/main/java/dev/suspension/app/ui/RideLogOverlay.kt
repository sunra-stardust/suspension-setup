package dev.suspension.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.suspension.app.R
import dev.suspension.app.care.CareFormat
import dev.suspension.app.data.AutoReason
import dev.suspension.app.data.BikeState
import dev.suspension.app.data.RideEntry
import dev.suspension.app.data.RowSpec
import dev.suspension.app.data.RowValues
import dev.suspension.app.data.Scenario
import dev.suspension.app.data.Vorlage
import dev.suspension.app.data.tag
import dev.suspension.app.ui.care.showDatePicker
import dev.suspension.app.ui.components.AppTextField
import dev.suspension.app.ui.components.ConfirmDialog
import dev.suspension.app.ui.components.GroupCard
import dev.suspension.app.ui.components.RowDivider
import dev.suspension.app.ui.components.SectionChips
import dev.suspension.app.ui.components.TwoColumnRow
import dev.suspension.app.ui.format.currentLocale
import dev.suspension.app.ui.format.formatStepValue
import dev.suspension.app.ui.theme.AppTheme
import java.time.LocalDate
import kotlin.math.roundToInt

private const val NEW = "new"
private const val MAX_TRACK_LENGTH = 80
private const val MAX_NOTE_LENGTH = 1000

/** Rides of the selected bike with the setup ridden, and a way back to each of them. */
@Composable
fun RideLogOverlay(model: RideLogViewModel, state: BikeState, onDismiss: () -> Unit) {
    val all by model.entries.collectAsState()
    val entries = all.filter { it.bikeId == state.bike.id }
    var form by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAuto by rememberSaveable { mutableStateOf(false) }

    val editing = entries.firstOrNull { it.id == form }
    if (form == NEW || editing != null) {
        RideForm(
            initial = editing,
            vorlagen = state.garage.vorlagen,
            opened = state.vorlage,
            onSave = { date, track, rating, note, vorlageId ->
                if (editing == null) model.add(date, track, rating, note, vorlageId)
                else model.edit(editing.copy(date = date, track = track, rating = rating, note = note))
                form = null
            },
            onClose = { form = null },
        )
        return
    }

    val (rides, copies) = entries.partition { it.autoReason == null }
    PickerScaffold(title = stringResource(R.string.title_with_vorlage, stringResource(R.string.log_title), state.vorlage.label()), onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.log_intro), style = AppTheme.type.rowHint, color = AppTheme.colors.dim)
            ApplyButton(stringResource(R.string.log_add)) { form = NEW }
            val card: @Composable (RideEntry) -> Unit = { entry ->
                EntryCard(
                    entry, state,
                    expanded = expandedId == entry.id,
                    onToggle = { expandedId = if (expandedId == entry.id) null else entry.id },
                    onRestore = { model.restore(entry); onDismiss() },
                    onEdit = { form = entry.id },
                    onDelete = { model.delete(entry) },
                )
            }
            if (rides.isEmpty()) Text(stringResource(R.string.log_empty), style = AppTheme.type.body, color = AppTheme.colors.ink)
            rides.forEach { card(it) }
            if (copies.isNotEmpty()) {
                ApplyButton(stringResource(if (showAuto) R.string.log_auto_hide else R.string.log_auto_show, copies.size)) { showAuto = !showAuto }
                if (showAuto) copies.forEach { card(it) }
            }
        }
    }
}

@Composable
private fun EntryCard(
    entry: RideEntry,
    now: BikeState,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRestore: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val type = AppTheme.type
    val colors = AppTheme.colors
    var confirmRestore by rememberSaveable(entry.id) { mutableStateOf(false) }
    var confirmDelete by rememberSaveable(entry.id) { mutableStateOf(false) }
    val title = entry.title()
    GroupCard {
        Column(modifier = Modifier.fillMaxWidth().clickable(onClickLabel = title, onClick = onToggle).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(title, style = type.rowLabel, color = colors.ink)
            entry.rating?.let { Text(ratingStars(it), style = type.body, color = colors.ink, modifier = Modifier.ratingDescription(it)) }
            Text(
                stringResource(R.string.log_conditions, entry.vorlageLabel(), entry.weightKg.roundToInt(), entry.tempC),
                style = type.rowHint, color = colors.dim,
            )
            if (entry.note.isNotEmpty()) Text(entry.note, style = type.body, color = colors.ink)
        }
        if (expanded) {
            Values(entry, now)
            RowDivider()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                ApplyButton(stringResource(R.string.log_restore)) { confirmRestore = true }
                if (entry.autoReason == null) ApplyButton(stringResource(R.string.log_edit), onClick = onEdit)
                ApplyButton(stringResource(R.string.action_delete)) { confirmDelete = true }
            }
        }
    }
    if (confirmRestore) {
        ConfirmDialog(
            text = stringResource(R.string.log_restore_confirm),
            confirmLabel = stringResource(R.string.log_restore_action),
            onConfirm = { confirmRestore = false; onRestore() },
            onDismiss = { confirmRestore = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            text = stringResource(R.string.care_entry_delete_confirm),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** The values ridden; where the same row shows something else today, that stands next to it. */
@Composable
private fun Values(entry: RideEntry, now: BikeState) {
    val then = entry.state(now.garage, now.fork.displayName, now.shock.displayName)
    val current = rememberBikeState(now.garage, entry.vorlageId)
    // The Vorlage may be deleted since: then there is nothing to compare with.
    val today = if (current.vorlage.id == entry.vorlageId) current.rows.associateBy { it.id } else emptyMap()
    for (group in then.groups) {
        RowDivider()
        Text(
            group.heading.resolve(), style = AppTheme.type.rowLabel, color = AppTheme.colors.ink,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
        for (row in group.rows) {
            val value = row.valueText(then) ?: continue
            val nowValue = today[row.id]?.valueText(current)
            TwoColumnRow(
                stringResource(row.labelResId),
                if (nowValue == null || nowValue == value) value else stringResource(R.string.log_value_changed, value, nowValue),
            )
        }
    }
}

/** Null = the app didn't know a value (no sticker pressure entered). */
@Composable
internal fun RowSpec.valueText(state: BikeState): String? = when (this) {
    is RowSpec.Stepper -> if (!startKnown) null else {
        val unit = unitResId?.let { " " + stringResource(it) }.orEmpty()
        formatStepValue(RowValues.stepper(this, state.edits[id]), step, currentLocale()) + unit
    }
    is RowSpec.Toggle -> RowValues.toggle(this, state.edits[id]).let { option -> optionLabels[option]?.let { stringResource(it) } ?: option }
}

@Composable
private fun RideEntry.title(): String {
    val day = CareFormat.date(date)
    val what = when (autoReason) {
        null -> track.ifEmpty { return day }
        AutoReason.RESET -> stringResource(R.string.log_auto_reset)
        AutoReason.PART_CHANGED -> stringResource(R.string.log_auto_part)
        AutoReason.RESTORED -> stringResource(R.string.log_auto_restored)
    }
    return "$day · $what"
}

@Composable
private fun RideEntry.vorlageLabel(): String =
    Scenario.entries.firstOrNull { it.tag == vorlageId }?.let { stringResource(it.labelResId) } ?: vorlageName.orEmpty()

private fun ratingStars(rating: Int) = "★".repeat(rating) + "☆".repeat(5 - rating)

@Composable
private fun Modifier.ratingDescription(rating: Int): Modifier {
    val text = stringResource(R.string.log_rating_value, rating)
    return semantics { contentDescription = text }
}

@Composable
private fun RideForm(
    initial: RideEntry?,
    vorlagen: List<Vorlage>,
    /** The Vorlage the log was opened from: preselected for a new ride. */
    opened: Vorlage,
    onSave: (LocalDate, track: String, rating: Int?, note: String, vorlageId: String) -> Unit,
    onClose: () -> Unit,
) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    val context = LocalContext.current
    val today = LocalDate.now()
    var day by rememberSaveable { mutableLongStateOf((initial?.date ?: today).toEpochDay()) }
    var track by rememberSaveable { mutableStateOf(initial?.track.orEmpty()) }
    var rating by rememberSaveable { mutableIntStateOf(initial?.rating ?: 0) }
    var note by rememberSaveable { mutableStateOf(initial?.note.orEmpty()) }
    var vorlageId by rememberSaveable { mutableStateOf(opened.id) }
    val date = LocalDate.ofEpochDay(day)
    val dateLabel = stringResource(R.string.care_field_date)

    PickerScaffold(title = stringResource(if (initial == null) R.string.log_add else R.string.log_edit), onDismiss = onClose) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // A logged ride keeps its Vorlage: its values were remembered with it.
            if (initial == null) {
                Text(stringResource(R.string.log_form_hint), style = type.rowHint, color = colors.dim)
                Column {
                    Text(stringResource(R.string.log_vorlage), style = type.rowHint, color = colors.dim)
                    SectionChips(
                        sectionIds = vorlagen.map { it.id },
                        selectedId = vorlageId,
                        labelFor = { id -> vorlagen.first { it.id == id }.label() },
                        onSelect = { vorlageId = it },
                        listState = rememberLazyListState(vorlagen.indexOfFirst { it.id == opened.id }.coerceAtLeast(0)),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(dateLabel, style = type.rowHint, color = colors.dim)
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.hit)
                        .clickable(onClickLabel = dateLabel) {
                            showDatePicker(context, minOf(date, today), today, "", null) { day = it.toEpochDay() }
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                ) { Text(CareFormat.date(date), style = type.body, color = colors.ink) }
            }
            AppTextField(track, { track = it.take(MAX_TRACK_LENGTH) }, stringResource(R.string.log_track), hint = stringResource(R.string.log_track_hint))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.log_rating), style = type.rowHint, color = colors.dim)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.selectableGroup()) {
                    for (value in 1..5) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.hit)
                                // Tapping the chosen one again removes the rating.
                                .selectable(selected = rating == value, role = Role.RadioButton) { rating = if (rating == value) 0 else value }
                                .ratingDescription(value),
                        ) { Text(if (value <= rating) "★" else "☆", style = type.rowLabel, color = colors.ink) }
                    }
                }
            }
            AppTextField(note, { note = it.take(MAX_NOTE_LENGTH) }, stringResource(R.string.log_note), hint = stringResource(R.string.log_note_hint), singleLine = false, minLines = 3)
            ApplyButton(stringResource(R.string.action_save)) { onSave(date, track.trim(), rating.takeIf { it > 0 }, note.trim(), vorlageId) }
        }
    }
}
