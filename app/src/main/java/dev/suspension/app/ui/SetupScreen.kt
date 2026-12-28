package dev.suspension.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.suspension.app.R
import dev.suspension.app.data.BikeState
import dev.suspension.app.data.ComponentKind
import dev.suspension.app.data.Deviation
import dev.suspension.app.data.Edit
import dev.suspension.app.data.Group
import dev.suspension.app.data.RotationDirection
import dev.suspension.app.data.RotationLogic
import dev.suspension.app.data.RowSpec
import dev.suspension.app.data.RowValues
import dev.suspension.app.data.Stripe
import dev.suspension.app.data.MAX_TEMP_C
import dev.suspension.app.data.MAX_WEIGHT_KG
import dev.suspension.app.data.MIN_TEMP_C
import dev.suspension.app.data.MIN_WEIGHT_KG
import dev.suspension.app.data.TEMP_STEP_C
import dev.suspension.app.data.roundToStep
import dev.suspension.app.data.Vorlage
import dev.suspension.app.ui.components.ConfirmDialog
import dev.suspension.app.ui.components.UnknownValueRow
import dev.suspension.app.ui.components.ValueDialog
import dev.suspension.app.ui.components.DampingRow
import dev.suspension.app.ui.components.GroupCard
import dev.suspension.app.ui.components.NameDialog
import dev.suspension.app.ui.components.RowDivider
import dev.suspension.app.ui.components.RowTexts
import dev.suspension.app.ui.components.dampingUnit
import dev.suspension.app.ui.components.ScenarioTabs
import dev.suspension.app.ui.components.StepperRow
import dev.suspension.app.ui.components.ToggleRow
import dev.suspension.app.ui.format.currentLocale
import dev.suspension.app.ui.format.formatPercent
import dev.suspension.app.ui.format.formatStepValue
import dev.suspension.app.ui.theme.AppTheme
import kotlin.math.roundToInt

@Composable
fun SetupScreen(
    state: BikeState,
    /** The same bike in the other Vorlagen: rows keep the size the largest of them needs. */
    otherStates: List<BikeState>,
    listState: LazyListState,
    bikeName: String,
    onVorlageSelected: (Vorlage) -> Unit,
    onEdit: (rowId: String, edit: Edit?) -> Unit,
    onForkPsi: (Double) -> Unit,
    onWeightChange: (Double) -> Unit,
    onTempChange: (Int) -> Unit,
    onOpenForkPicker: () -> Unit,
    onOpenShockPicker: () -> Unit,
    onOpenBikes: () -> Unit,
    onOpenRideLog: () -> Unit,
    onOpenDiagnose: () -> Unit,
    onAddVorlage: (name: String) -> Unit,
    onRenameVorlage: (Vorlage, name: String) -> Unit,
    onDeleteVorlage: (Vorlage) -> Unit,
) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    val (weightKg, tempC, vorlagen) = state.garage
    val selectedVorlage = state.vorlage
    val edits = state.edits
    val fork = state.fork
    val shock = state.shock
    var askForkPsi by rememberSaveable { mutableStateOf(false) }
    var vorlageDialog by rememberSaveable { mutableStateOf(VorlageDialog.NONE) }
    val switchBike = stringResource(R.string.bike_switch_hint)

    Column(modifier = Modifier.fillMaxSize()) {
        // Sticky header — belongs to Setup only (spec §5).
        Column(modifier = Modifier.background(colors.surface)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Tapping the title opens the bike list (switch, add, copy …).
                Text(
                    text = stringResource(R.string.app_header_title, bikeName) + " ▾",
                    style = type.screenTitle,
                    color = colors.ink,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clickable(onClickLabel = switchBike, onClick = onOpenBikes)
                        .wrapContentHeight(Alignment.CenterVertically),
                )
                // Read-only reminder of the conditions everything below is calculated for.
                Text(
                    text = stringResource(R.string.header_conditions, weightKg.roundToInt(), tempC),
                    style = type.body,
                    color = colors.dim,
                )
            }
            ScenarioTabs(
                vorlagen = vorlagen,
                selected = selectedVorlage,
                labelFor = { it.label() },
                onSelect = onVorlageSelected,
                addLabel = stringResource(R.string.vorlage_new),
                onAdd = { vorlageDialog = VorlageDialog.NEW },
            )
            // Own Vorlagen can be renamed and deleted; built-ins only adapted through their values.
            // Once there is one, the line keeps its place for all Vorlagen, so switching never moves the list.
            if (vorlagen.any { it.builtIn == null }) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp).heightIn(min = 44.dp),
                ) {
                    if (selectedVorlage.builtIn == null) {
                        TextAction(stringResource(R.string.action_rename)) { vorlageDialog = VorlageDialog.RENAME }
                        TextAction(stringResource(R.string.action_delete)) { vorlageDialog = VorlageDialog.DELETE }
                    }
                }
            }
            RowDivider()
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConditionsCard(weightKg, onWeightChange, tempC, onTempChange)
                    ApplyButton(stringResource(R.string.log_open), onClick = onOpenRideLog)
                    ApplyButton(stringResource(R.string.diagnose_open), onClick = onOpenDiagnose)
                }
            }
            items(state.groups) { group ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val openPicker = when (group.component) {
                        ComponentKind.FORK -> onOpenForkPicker
                        ComponentKind.SHOCK -> onOpenShockPicker
                        null -> null
                    }
                    GroupHeadingText(group = group, onClick = openPicker)
                    val needsCheck = when (group.component) {
                        ComponentKind.FORK -> fork.needsCheck
                        ComponentKind.SHOCK -> shock.needsCheck
                        null -> false
                    }
                    if (needsCheck && openPicker != null) {
                        Text(
                            text = stringResource(R.string.setup_needs_check),
                            style = type.rowHint,
                            color = colors.ink,
                            modifier = Modifier.clickable(onClick = openPicker),
                        )
                    }
                    GroupCard {
                        group.rows.forEachIndexed { index, row ->
                            if (index > 0) RowDivider()
                            val others = otherStates.mapNotNull { other -> other.rows.firstOrNull { it.id == row.id }?.texts(other.edits[row.id]) }
                            ParamRow(row, edits[row.id], { onEdit(row.id, it) }, group.component, others, onEnterStart = { askForkPsi = true })
                        }
                    }
                    val stickerPsi = fork.baselinePsi
                    if (group.component == ComponentKind.FORK && fork.pressureChart == null && stickerPsi != null) {
                        TextAction(
                            if (state.forkPsiEntered) stringResource(R.string.psi_change, stickerPsi.roundToInt())
                            else stringResource(R.string.psi_dialog_title),
                        ) { askForkPsi = true }
                    }
                }
            }
            item {
                Text(
                    text = stringResource(
                        // The ridefox.com tip only helps when there is a Fox part on the bike.
                        if (state.traits.foxOnBike) R.string.setup_footer_note
                        else R.string.setup_footer_note_generic,
                    ),
                    style = type.rowHint,
                    color = colors.dim,
                )
            }
        }
    }

    if (askForkPsi) {
        ValueDialog(
            title = stringResource(R.string.psi_dialog_title),
            label = stringResource(R.string.unit_psi),
            hint = stringResource(R.string.psi_dialog_hint),
            initial = fork.baselinePsi?.takeIf { state.forkPsiEntered }?.roundToInt()?.toString().orEmpty(),
            min = MIN_FORK_PSI,
            max = fork.maxPressurePsi ?: MAX_FORK_PSI,
            step = 1.0,
            onConfirm = { onForkPsi(roundToStep(it, 1.0)); askForkPsi = false },
            onDismiss = { askForkPsi = false },
        )
    }

    VorlageDialogs(
        dialog = vorlageDialog,
        selected = selectedVorlage,
        onAdd = onAddVorlage,
        onRename = onRenameVorlage,
        onDelete = onDeleteVorlage,
        onClose = { vorlageDialog = VorlageDialog.NONE },
    )
}

private const val MIN_FORK_PSI = 20.0
private const val MAX_FORK_PSI = 300.0

/** Upper limit for typed values of rows without one of their own: a typo guard, not a manufacturer limit. */
private fun typedMax(row: RowSpec.Stepper): Double = row.max ?: when {
    isDampingRow(row) -> 40.0
    row.id == "f_psi" -> MAX_FORK_PSI
    row.unitResId == R.string.unit_bar -> 10.0
    else -> 1000.0
}

private enum class VorlageDialog { NONE, NEW, RENAME, DELETE }

@Composable
private fun VorlageDialogs(
    dialog: VorlageDialog,
    selected: Vorlage,
    onAdd: (String) -> Unit,
    onRename: (Vorlage, String) -> Unit,
    onDelete: (Vorlage) -> Unit,
    onClose: () -> Unit,
) {
    val selectedName = selected.label()
    when (dialog) {
        VorlageDialog.NEW -> NameDialog(
            title = stringResource(R.string.vorlage_new),
            hint = stringResource(R.string.vorlage_new_hint, selectedName),
            initial = "",
            onConfirm = { onAdd(it); onClose() },
            onDismiss = onClose,
        )
        VorlageDialog.RENAME -> NameDialog(
            title = stringResource(R.string.action_rename),
            hint = null,
            initial = selectedName,
            onConfirm = { onRename(selected, it); onClose() },
            onDismiss = onClose,
        )
        VorlageDialog.DELETE -> ConfirmDialog(
            text = stringResource(R.string.vorlage_delete_confirm, selectedName),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { onDelete(selected); onClose() },
            onDismiss = onClose,
        )
        VorlageDialog.NONE -> Unit
    }
}

@Composable
private fun TextAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = AppTheme.type.rowHint,
        color = AppTheme.colors.ink,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clickable(onClickLabel = label, onClick = onClick)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}

/**
 * Rider weight and riding temperature: plain quantities (`+`/`−`, Change 01 §2) that apply to
 * every scenario. Both are global — the weather doesn't change with the terrain category.
 */
@Composable
private fun ConditionsCard(
    weightKg: Double,
    onWeightChange: (Double) -> Unit,
    tempC: Int,
    onTempChange: (Int) -> Unit,
) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    var enterWeight by rememberSaveable { mutableStateOf(false) }
    var enterTemp by rememberSaveable { mutableStateOf(false) }
    if (enterWeight) {
        ValueDialog(
            title = stringResource(R.string.label_rider_weight),
            label = stringResource(R.string.unit_kg),
            hint = stringResource(R.string.hint_rider_weight),
            initial = weightKg.roundToInt().toString(),
            min = MIN_WEIGHT_KG, max = MAX_WEIGHT_KG, step = 1.0,
            onConfirm = { onWeightChange(it); enterWeight = false },
            onDismiss = { enterWeight = false },
        )
    }
    if (enterTemp) {
        ValueDialog(
            title = stringResource(R.string.label_temperature),
            label = stringResource(R.string.unit_celsius),
            hint = null,
            initial = tempC.toString(),
            min = MIN_TEMP_C.toDouble(), max = MAX_TEMP_C.toDouble(), step = 1.0,
            onConfirm = { onTempChange(it.roundToInt()); enterTemp = false },
            onDismiss = { enterTemp = false },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = stringResource(R.string.group_conditions), style = type.groupHeading, color = colors.ink)
        GroupCard {
            StepperRow(
                stripe = colors.neutral,
                label = stringResource(R.string.label_rider_weight),
                unit = stringResource(R.string.unit_kg),
                hint = stringResource(R.string.hint_rider_weight),
                valueText = weightKg.roundToInt().toString(),
                onDecrement = { onWeightChange(weightKg - 1) },
                onIncrement = { onWeightChange(weightKg + 1) },
                onValueClick = { enterWeight = true },
            )
            RowDivider()
            StepperRow(
                stripe = colors.neutral,
                label = stringResource(R.string.label_temperature),
                unit = stringResource(R.string.unit_celsius),
                hint = stringResource(R.string.hint_temperature),
                valueText = tempC.toString(),
                onDecrement = { onTempChange(tempC - TEMP_STEP_C) },
                onIncrement = { onTempChange(tempC + TEMP_STEP_C) },
                onValueClick = { enterTemp = true },
            )
        }
    }
}

@Composable
private fun GroupHeadingText(group: Group, onClick: (() -> Unit)?) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    val changeHint = stringResource(R.string.change_component_hint)
    Column(
        modifier = if (onClick != null) Modifier.clickable(onClickLabel = changeHint, onClick = onClick) else Modifier,
    ) {
        Text(text = group.heading.resolve(), style = type.groupHeading, color = colors.ink)
        if (onClick != null) {
            Text(text = changeHint, style = type.rowHint, color = colors.dim)
        }
    }
}

/** "Fox: 10 · für 5 °C: 12": what the figure was before the riding temperature moved it. */
@Composable
private fun RowSpec.Stepper.baseText(): String? {
    val temp = adjustedForC ?: return null
    val base = baseValue ?: return null
    val before = formatStepValue(base, step, currentLocale())
    val now = formatStepValue(start, step, currentLocale())
    return referenceMaker?.let { stringResource(R.string.base_value_maker, it, before, temp, now) }
        ?: stringResource(R.string.base_value_start, before, temp, now)
}

/** Rotation control (Change 01): every damping circuit — LSC/HSC/LSR/HSR or a single rebound. */
private fun isDampingRow(row: RowSpec): Boolean = row.stripe == Stripe.COMP || row.stripe == Stripe.REB

/** What the row shows for [edit]: hint, value, unit and the distance to the starting value. */
@Composable
private fun RowSpec.texts(edit: Edit?): RowTexts {
    val hint = hint?.resolve()
    return when (this) {
        is RowSpec.Stepper -> {
            val value = RowValues.stepper(this, edit)
            RowTexts(
                hint = when {
                    isDampingRow(this) -> listOfNotNull(hint, baseText()).joinToString("\n").ifEmpty { null }
                    derivedPercentDivisor != null -> stringResource(R.string.sag_percent_hint, formatPercent(value, derivedPercentDivisor, currentLocale()))
                    else -> hint
                },
                value = formatStepValue(value, step, currentLocale()),
                deviation = Deviation.of(this, value)?.text(),
                unit = if (isDampingRow(this)) dampingUnit(isOpen = value > 0.0) else unitResId?.let { stringResource(it) },
            )
        }
        is RowSpec.Toggle -> {
            val value = RowValues.toggle(this, edit)
            val optionLabel: @Composable (String) -> String = { option -> optionLabels[option]?.let { stringResource(it) } ?: option }
            RowTexts(hint, optionLabel(value), Deviation.of(this, value)?.text(optionLabel))
        }
    }
}

@Composable
private fun ParamRow(
    row: RowSpec,
    edit: Edit?,
    onEdit: (Edit?) -> Unit,
    component: ComponentKind?,
    others: List<RowTexts>,
    onEnterStart: () -> Unit,
) {
    val colors = AppTheme.colors
    val label = stringResource(row.labelResId)
    val texts = row.texts(edit)
    val stripeColor = row.stripe.color(colors)
    val locale = currentLocale()

    when (row) {
        is RowSpec.Stepper -> {
            if (!row.startKnown) {
                UnknownValueRow(stripeColor, label, texts.hint, stringResource(R.string.psi_enter), onEnterStart)
                return
            }
            val value = RowValues.stepper(row, edit)
            val setValue = { newValue: Double -> onEdit(RowValues.editFor(row, newValue)) }

            var enterValue by rememberSaveable(row.id) { mutableStateOf(false) }
            val unit = row.unitResId?.let { stringResource(it) }
            if (enterValue) {
                ValueDialog(
                    title = label,
                    label = unit ?: stringResource(R.string.value_clicks_label),
                    hint = null,
                    initial = formatStepValue(value, row.step, locale),
                    min = 0.0, max = typedMax(row), step = row.step,
                    onConfirm = { setValue(roundToStep(it, minOf(row.step, 1.0))); enterValue = false },
                    onDismiss = { enterValue = false },
                )
            }

            if (isDampingRow(row)) {
                val componentPrefix = when (component) {
                    ComponentKind.FORK -> stringResource(R.string.prefix_gabel)
                    ComponentKind.SHOCK -> stringResource(R.string.prefix_daempfer)
                    null -> ""
                }
                // No published click total: only fully closed is a known stop.
                val max = row.max ?: Double.MAX_VALUE
                DampingRow(
                    stripe = stripeColor,
                    label = label,
                    hint = texts.hint,
                    valueText = texts.value,
                    isOpen = value > 0.0,
                    isRebound = row.stripe == Stripe.REB,
                    atZero = value <= 0.0,
                    atMax = value >= max,
                    a11yBase = "$componentPrefix $label".trim(),
                    onClockwise = { setValue(RotationLogic.nextValue(RotationDirection.CLOCKWISE, value, max)) },
                    onCounterClockwise = { setValue(RotationLogic.nextValue(RotationDirection.COUNTER_CLOCKWISE, value, max)) },
                    deviation = texts.deviation,
                    onValueClick = { enterValue = true },
                    others = others,
                )
                return
            }

            StepperRow(
                stripe = stripeColor,
                label = label,
                unit = unit,
                hint = texts.hint,
                valueText = texts.value,
                onDecrement = { setValue(value - row.step) },
                onIncrement = { setValue(value + row.step) },
                deviation = texts.deviation,
                onValueClick = { enterValue = true },
                others = others,
            )
        }
        is RowSpec.Toggle -> {
            val value = RowValues.toggle(row, edit)
            ToggleRow(
                stripe = stripeColor,
                label = label,
                hint = texts.hint,
                valueText = texts.value,
                onToggle = {
                    val currentIndex = row.options.indexOf(value).coerceAtLeast(0)
                    onEdit(RowValues.editFor(row, row.options[(currentIndex + 1) % row.options.size]))
                },
                deviation = texts.deviation,
                others = others,
            )
        }
    }
}

/** Built-in Vorlagen are translated; the rider's own carry the name they gave them. */
@Composable
fun Vorlage.label(): String = builtIn?.let { stringResource(it.labelResId) } ?: name.orEmpty()