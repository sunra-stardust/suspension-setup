package dev.suspension.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.suspension.app.R
import dev.suspension.app.data.CUSTOM_ID
import dev.suspension.app.data.ComponentCatalog
import dev.suspension.app.data.ForkModel
import dev.suspension.app.data.ReboundMode
import dev.suspension.app.data.ShockModel
import dev.suspension.app.data.SpringType
import dev.suspension.app.ui.format.currentLocale
import dev.suspension.app.ui.format.formatStepValue
import dev.suspension.app.ui.components.GroupCard
import dev.suspension.app.ui.components.RowDivider
import dev.suspension.app.ui.components.StepperRow
import dev.suspension.app.ui.components.UnknownValueRow
import dev.suspension.app.ui.components.ValueDialog
import dev.suspension.app.ui.theme.AppTheme

@Composable
internal fun PickerScaffold(
    title: String,
    onDismiss: () -> Unit,
    /** The system Back gesture; screens with steps go back one step instead of closing. */
    onBack: () -> Unit = onDismiss,
    /** Stays in place below the title while the content scrolls. */
    header: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    BackHandler(onBack = onBack)
    val colors = AppTheme.colors
    val type = AppTheme.type
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = title, style = type.screenTitle, color = colors.ink)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 8.dp),
            ) {
                Text(text = stringResource(R.string.picker_close), style = type.rowLabel, color = colors.dim)
            }
        }
        header()
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item { content() }
        }
    }
}

/** Catalog items whose maker or name contains [query] (case-insensitive), grouped by maker in alphabetical order. */
internal fun <T> groupByMaker(items: List<T>, query: String, maker: (T) -> String?, name: (T) -> String): List<Pair<String, List<T>>> {
    val q = query.trim().lowercase()
    return items
        .filter { q.isEmpty() || "${maker(it).orEmpty()} ${name(it)}".lowercase().contains(q) }
        .groupBy { maker(it).orEmpty() }
        .toList()
        .sortedBy { it.first.lowercase() }
}

/** Search field + catalog rows grouped under maker headings; "nothing found" points to the own-model form below. */
@Composable
internal fun <T> ByMakerList(items: List<T>, maker: (T) -> String?, name: (T) -> String, row: @Composable (T) -> Unit) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    var query by rememberSaveable { mutableStateOf("") }
    val groups = groupByMaker(items, query, maker, name)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupCard {
            CustomTextField(
                label = stringResource(R.string.picker_search_label),
                value = query,
                placeholder = stringResource(R.string.picker_search_placeholder),
                onValueChange = { query = it },
            )
        }
        if (groups.isEmpty()) {
            Text(text = stringResource(R.string.picker_search_no_match), style = type.rowHint, color = colors.dim)
        }
        groups.forEach { (makerName, group) ->
            if (makerName.isNotEmpty()) Text(text = makerName, style = type.groupHeading, color = colors.ink, modifier = Modifier.padding(top = 8.dp))
            GroupCard {
                group.forEachIndexed { index, item ->
                    if (index > 0) RowDivider()
                    row(item)
                }
            }
        }
    }
}

@Composable
internal fun CatalogRow(name: String, details: List<String>, selected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = name, onClick = onClick)
            .background(if (selected) colors.hit else colors.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(text = name, style = type.rowLabel, color = colors.ink)
        details.forEach { Text(text = it, style = type.rowHint, color = colors.dim) }
    }
}

@Composable
internal fun CustomTextField(label: String, value: String, placeholder: String, onValueChange: (String) -> Unit) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(text = label, style = type.rowLabel, color = colors.ink)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.hit)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            if (value.isEmpty()) {
                Text(text = placeholder, style = type.body, color = colors.dim)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = TextStyle(color = colors.ink, fontSize = type.body.fontSize, fontFamily = type.body.fontFamily),
                cursorBrush = SolidColor(colors.ink),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
    }
}

@Composable
private fun BoolToggleRow(label: String, value: Boolean, onToggle: () -> Unit) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(onClickLabel = label, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = type.rowLabel, color = colors.ink, modifier = Modifier.weight(1f))
        Text(text = stringResource(if (value) R.string.picker_yes else R.string.picker_no), style = type.rowLabel, color = colors.dim)
    }
}

@Composable
internal fun ApplyButton(label: String = stringResource(R.string.picker_custom_apply), onClick: () -> Unit) {
    val colors = AppTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.hit)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
    ) {
        Text(text = label, style = AppTheme.type.rowLabel, color = colors.ink)
    }
}

/** "Model year 2025" / "Model years 2025, 2026"; null when no source document names one. */
@Composable
private fun modelYearsText(years: List<Int>): String? =
    if (years.isEmpty()) null else pluralStringResource(R.plurals.picker_model_years, years.size, years.sorted().joinToString(", "))

/** By name, then travel, newest model year first; many Fox forks differ only in those. */
private val forksForPicker by lazy {
    ComponentCatalog.forks.sortedWith(compareBy({ it.displayName }, { it.travelMm }, { -(it.modelYears.maxOrNull() ?: 0) }))
}

/** By name, then size, newest model year first. */
private val shocksForPicker by lazy {
    ComponentCatalog.shocks.sortedWith(
        compareBy({ it.displayName }, { it.eyeToEyeMm }, { it.strokeMm }, { -(it.modelYears.maxOrNull() ?: 0) }),
    )
}

/** Explains the "?" of [clickSummary] once for the whole list. */
@Composable
private fun UnpublishedNote() {
    Text(
        text = stringResource(R.string.picker_unpublished_note), style = AppTheme.type.rowHint, color = AppTheme.colors.dim,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun clickSummary(lscMax: Int?, hscMax: Int?, hasHsc: Boolean, reboundMode: ReboundMode, reboundMax: Int?, hsrMax: Int?, hasHsr: Boolean): String {
    val unpublished = stringResource(R.string.picker_unpublished)
    val hsc = if (hasHsc) hscMax?.toString() ?: unpublished else stringResource(R.string.picker_none)
    val reb = reboundMax?.toString() ?: unpublished
    val rebound = if (reboundMode == ReboundMode.SPLIT && hasHsr) {
        stringResource(R.string.picker_split_rebound, reb, hsrMax?.toString() ?: unpublished)
    } else {
        reb
    }
    return stringResource(R.string.picker_clicks_summary, lscMax?.toString() ?: unpublished, hsc, rebound)
}

@Composable
fun ForkPickerOverlay(
    currentForkId: String,
    initialCustomFork: ForkModel,
    onSelectCatalog: (ForkModel) -> Unit,
    onSaveCustom: (ForkModel) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    val type = AppTheme.type

    PickerScaffold(title = stringResource(R.string.picker_title_fork), onDismiss = onDismiss) {
        UnpublishedNote()
        ByMakerList(forksForPicker, maker = { it.chartSource }, name = { it.displayName }) { fork ->
            val details = buildList {
                modelYearsText(fork.modelYears)?.let(::add) // first: entries may differ only in their years
                add(clickSummary(fork.lscMax, fork.hscMax, fork.hasHsc, fork.reboundMode, fork.reboundMax, fork.hsrMax, fork.hasHsr))
                if (fork.pressureChart != null) add(stringResource(R.string.picker_has_chart))
            }
            CatalogRow(
                name = "${fork.displayName} — ${stringResource(R.string.picker_travel, fork.travelMm)}",
                details = details,
                selected = fork.id == currentForkId,
                onClick = { onSelectCatalog(fork); onDismiss() },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 20.dp)) {
            Text(text = stringResource(R.string.picker_custom_title), style = type.groupHeading, color = colors.ink)
            Text(text = stringResource(R.string.picker_custom_no_weight_scaling), style = type.rowHint, color = colors.dim)
            if (initialCustomFork.needsCheck) Text(text = stringResource(R.string.picker_custom_needs_check), style = type.rowHint, color = colors.ink)

            var name by rememberSaveable { mutableStateOf(initialCustomFork.displayName) }
            var travel by rememberSaveable { mutableStateOf(initialCustomFork.travelMm.toDouble()) }
            var lscMax by rememberSaveable { mutableStateOf((initialCustomFork.lscMax ?: 16).toDouble()) }
            var hscAvailable by rememberSaveable { mutableStateOf(initialCustomFork.hasHsc) }
            var hscMax by rememberSaveable { mutableStateOf((initialCustomFork.hscMax ?: 8).toDouble()) }
            var split by rememberSaveable { mutableStateOf(initialCustomFork.reboundMode == ReboundMode.SPLIT) }
            var reboundMax by rememberSaveable { mutableStateOf((initialCustomFork.reboundMax ?: 16).toDouble()) }
            var hsrMax by rememberSaveable { mutableStateOf((initialCustomFork.hsrMax ?: 8).toDouble()) }
            var psi by rememberSaveable { mutableStateOf(initialCustomFork.baselinePsi) }
            var askPsi by rememberSaveable { mutableStateOf(false) }

            GroupCard {
                CustomTextField(
                    label = stringResource(R.string.picker_custom_name_label),
                    value = name,
                    placeholder = stringResource(R.string.picker_custom_name_placeholder),
                    onValueChange = { name = it },
                )
                RowDivider()
                StepperRow(colors.spring, stringResource(R.string.picker_custom_travel_fork), stringResource(R.string.unit_mm), null, travel.toInt().toString(), { travel = (travel - 5).coerceAtLeast(80.0) }, { travel = (travel + 5).coerceAtMost(220.0) })
                RowDivider()
                StepperRow(colors.comp, stringResource(R.string.picker_custom_lsc_max), null, null, lscMax.toInt().toString(), { lscMax = (lscMax - 1).coerceAtLeast(1.0) }, { lscMax = (lscMax + 1).coerceAtMost(40.0) })
                RowDivider()
                BoolToggleRow(stringResource(R.string.picker_custom_hsc_available), hscAvailable) { hscAvailable = !hscAvailable }
                if (hscAvailable) {
                    RowDivider()
                    StepperRow(colors.comp, stringResource(R.string.picker_custom_hsc_max), null, null, hscMax.toInt().toString(), { hscMax = (hscMax - 1).coerceAtLeast(1.0) }, { hscMax = (hscMax + 1).coerceAtMost(40.0) })
                }
                RowDivider()
                BoolToggleRow(stringResource(R.string.picker_custom_rebound_split), split) { split = !split }
                RowDivider()
                StepperRow(colors.reb, stringResource(R.string.picker_custom_rebound_max), null, null, reboundMax.toInt().toString(), { reboundMax = (reboundMax - 1).coerceAtLeast(1.0) }, { reboundMax = (reboundMax + 1).coerceAtMost(40.0) })
                if (split) {
                    RowDivider()
                    StepperRow(colors.reb, stringResource(R.string.picker_custom_hsr_max), null, null, hsrMax.toInt().toString(), { hsrMax = (hsrMax - 1).coerceAtLeast(1.0) }, { hsrMax = (hsrMax + 1).coerceAtMost(40.0) })
                }
                RowDivider()
                val current = psi
                if (current == null) {
                    UnknownValueRow(colors.spring, stringResource(R.string.picker_custom_psi_baseline), null, stringResource(R.string.psi_enter)) { askPsi = true }
                } else {
                    StepperRow(
                        colors.spring, stringResource(R.string.picker_custom_psi_baseline), stringResource(R.string.unit_psi), null, current.toInt().toString(),
                        { psi = (current - 1).coerceAtLeast(20.0) }, { psi = (current + 1).coerceAtMost(300.0) },
                        onValueClick = { askPsi = true },
                    )
                }
                if (askPsi) {
                    ValueDialog(
                        title = stringResource(R.string.picker_custom_psi_baseline),
                        label = stringResource(R.string.unit_psi),
                        hint = stringResource(R.string.psi_dialog_hint),
                        initial = current?.toInt()?.toString().orEmpty(),
                        min = 20.0, max = 300.0, step = 1.0,
                        onConfirm = { psi = kotlin.math.round(it); askPsi = false },
                        onDismiss = { askPsi = false },
                    )
                }
            }

            ApplyButton {
                onSaveCustom(
                    ForkModel(
                        id = CUSTOM_ID,
                        displayName = name.trim(),
                        travelMm = travel.toInt(),
                        lscMax = lscMax.toInt(),
                        hscMax = if (hscAvailable) hscMax.toInt() else null,
                        reboundMode = if (split) ReboundMode.SPLIT else ReboundMode.SINGLE,
                        reboundMax = reboundMax.toInt(),
                        hsrMax = if (split) hsrMax.toInt() else null,
                        pressureChart = null,
                        baselinePsi = psi,
                        maxPressurePsi = null,
                        spacersStock = null,
                        spacersMax = null,
                    ),
                )
                onDismiss()
            }
        }
    }
}

@Composable
fun ShockPickerOverlay(
    currentShockId: String,
    initialCustomShock: ShockModel,
    onSelectCatalog: (ShockModel) -> Unit,
    onSaveCustom: (ShockModel) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    val type = AppTheme.type

    PickerScaffold(title = stringResource(R.string.picker_title_shock), onDismiss = onDismiss) {
        UnpublishedNote()
        ByMakerList(shocksForPicker, maker = { it.maker }, name = { it.displayName }) { shock ->
            val details = buildList {
                modelYearsText(shock.modelYears)?.let(::add)
                add(clickSummary(shock.lscMax, shock.hscMax, shock.hasHsc, shock.reboundMode, shock.reboundMax, shock.hsrMax, shock.hasHsr))
                if (shock.hasClimbLever) add(stringResource(R.string.picker_has_lever))
            }
            CatalogRow(
                name = "${shock.displayName} — ${stringResource(R.string.picker_stroke, shock.eyeToEyeMm, formatStepValue(shock.strokeMm, 0.5, currentLocale()))}",
                details = details,
                selected = shock.id == currentShockId,
                onClick = { onSelectCatalog(shock); onDismiss() },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 20.dp)) {
            Text(text = stringResource(R.string.picker_custom_title), style = type.groupHeading, color = colors.ink)
            if (initialCustomShock.needsCheck) Text(text = stringResource(R.string.picker_custom_needs_check), style = type.rowHint, color = colors.ink)

            var name by rememberSaveable { mutableStateOf(initialCustomShock.displayName) }
            var stroke by rememberSaveable { mutableStateOf(initialCustomShock.strokeMm) }
            var eyeToEye by rememberSaveable { mutableStateOf(initialCustomShock.eyeToEyeMm.toDouble()) }
            var lscMax by rememberSaveable { mutableStateOf((initialCustomShock.lscMax ?: 16).toDouble()) }
            var hscAvailable by rememberSaveable { mutableStateOf(initialCustomShock.hasHsc) }
            var hscMax by rememberSaveable { mutableStateOf((initialCustomShock.hscMax ?: 8).toDouble()) }
            var split by rememberSaveable { mutableStateOf(initialCustomShock.reboundMode == ReboundMode.SPLIT) }
            var reboundMax by rememberSaveable { mutableStateOf((initialCustomShock.reboundMax ?: 16).toDouble()) }
            var hsrMax by rememberSaveable { mutableStateOf((initialCustomShock.hsrMax ?: 8).toDouble()) }
            var lever by rememberSaveable { mutableStateOf(initialCustomShock.hasClimbLever) }
            var rate by rememberSaveable { mutableStateOf(initialCustomShock.customSpringLbs ?: 500.0) }
            var air by rememberSaveable { mutableStateOf(initialCustomShock.isAir) }

            GroupCard {
                CustomTextField(
                    label = stringResource(R.string.picker_custom_name_label),
                    value = name,
                    placeholder = stringResource(R.string.picker_custom_name_placeholder),
                    onValueChange = { name = it },
                )
                RowDivider()
                StepperRow(colors.spring, stringResource(R.string.picker_custom_stroke_shock), stringResource(R.string.unit_mm), null, formatStepValue(stroke, 2.5, currentLocale()), { stroke = (stroke - 2.5).coerceAtLeast(30.0) }, { stroke = (stroke + 2.5).coerceAtMost(90.0) })
                RowDivider()
                StepperRow(colors.spring, stringResource(R.string.picker_custom_eye_to_eye_shock), stringResource(R.string.unit_mm), null, eyeToEye.toInt().toString(), { eyeToEye = (eyeToEye - 5).coerceAtLeast(150.0) }, { eyeToEye = (eyeToEye + 5).coerceAtMost(270.0) })
                RowDivider()
                StepperRow(colors.comp, stringResource(R.string.picker_custom_lsc_max), null, null, lscMax.toInt().toString(), { lscMax = (lscMax - 1).coerceAtLeast(1.0) }, { lscMax = (lscMax + 1).coerceAtMost(40.0) })
                RowDivider()
                BoolToggleRow(stringResource(R.string.picker_custom_hsc_available), hscAvailable) { hscAvailable = !hscAvailable }
                if (hscAvailable) {
                    RowDivider()
                    StepperRow(colors.comp, stringResource(R.string.picker_custom_hsc_max), null, null, hscMax.toInt().toString(), { hscMax = (hscMax - 1).coerceAtLeast(1.0) }, { hscMax = (hscMax + 1).coerceAtMost(40.0) })
                }
                RowDivider()
                BoolToggleRow(stringResource(R.string.picker_custom_rebound_split), split) { split = !split }
                RowDivider()
                StepperRow(colors.reb, stringResource(R.string.picker_custom_rebound_max), null, null, reboundMax.toInt().toString(), { reboundMax = (reboundMax - 1).coerceAtLeast(1.0) }, { reboundMax = (reboundMax + 1).coerceAtMost(40.0) })
                if (split) {
                    RowDivider()
                    StepperRow(colors.reb, stringResource(R.string.picker_custom_hsr_max), null, null, hsrMax.toInt().toString(), { hsrMax = (hsrMax - 1).coerceAtLeast(1.0) }, { hsrMax = (hsrMax + 1).coerceAtMost(40.0) })
                }
                RowDivider()
                BoolToggleRow(stringResource(R.string.picker_custom_lever), lever) { lever = !lever }
                RowDivider()
                BoolToggleRow(stringResource(R.string.picker_custom_air), air) { air = !air }
                if (!air) {
                    RowDivider()
                    StepperRow(colors.spring, stringResource(R.string.picker_custom_rate_baseline), stringResource(R.string.unit_lbs), null, rate.toInt().toString(), { rate = (rate - 25).coerceAtLeast(150.0) }, { rate = (rate + 25).coerceAtMost(900.0) })
                }
            }

            ApplyButton {
                onSaveCustom(
                    ShockModel(
                        id = CUSTOM_ID,
                        displayName = name.trim(),
                        strokeMm = stroke,
                        eyeToEyeMm = eyeToEye.toInt(),
                        lscMax = lscMax.toInt(),
                        hscMax = if (hscAvailable) hscMax.toInt() else null,
                        reboundMode = if (split) ReboundMode.SPLIT else ReboundMode.SINGLE,
                        reboundMax = reboundMax.toInt(),
                        hsrMax = if (split) hsrMax.toInt() else null,
                        hasClimbLever = lever,
                        customSpringLbs = if (air) null else rate,
                        spring = if (air) SpringType.AIR else SpringType.COIL,
                        preloadHintResId = R.string.hint_s_pre_generic,
                        preloadRangeResId = R.string.range_preload_generic,
                    ),
                )
                onDismiss()
            }
        }
    }
}
