package dev.suspension.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.suspension.app.R
import dev.suspension.app.data.AppLanguage
import dev.suspension.app.data.BikeProfile
import dev.suspension.app.data.BikeTraits
import dev.suspension.app.data.Trait
import dev.suspension.app.data.ForkModel
import dev.suspension.app.data.ReboundMode
import dev.suspension.app.data.RotationDirection
import dev.suspension.app.data.ShockModel
import dev.suspension.app.data.roundToStep
import dev.suspension.app.ui.components.ConfirmDialog
import dev.suspension.app.ui.components.GroupCard
import dev.suspension.app.ui.components.RotationIcon
import dev.suspension.app.ui.components.RowDivider
import dev.suspension.app.ui.components.TwoColumnRow
import dev.suspension.app.ui.format.currentLocale
import dev.suspension.app.ui.format.formatStepValue
import dev.suspension.app.ui.theme.AppTheme
import dev.suspension.app.update.UpdateViewModel

/** Target-sag rows: label, share of travel in %, fork (true) or shock (false). */
private val SAG_TARGETS = listOf(
    Triple(R.string.basics_targets_row_1_label, 15, true),
    Triple(R.string.basics_targets_row_2_label, 18, true),
    Triple(R.string.basics_targets_row_3_label, 20, true),
    Triple(R.string.basics_targets_row_4_label, 25, false),
    Triple(R.string.basics_targets_row_5_label, 30, false),
    Triple(R.string.basics_targets_row_6_label, 32, false),
)

@Composable
fun BasicsScreen(
    listState: LazyListState,
    bike: BikeProfile,
    fork: ForkModel,
    shock: ShockModel,
    updates: UpdateViewModel?,
    /** What the app knows about this bike's parts (Fox, air shock). */
    traits: BikeTraits,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onReset: () -> Unit,
    backup: @Composable () -> Unit,
) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    // Air shocks have no spring rate and no preload: texts about them use the air wording.
    val air = traits.has(Trait.SHOCK_AIR)
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    if (confirmReset) {
        ConfirmDialog(
            text = stringResource(R.string.reset_confirm),
            confirmLabel = stringResource(R.string.reset_confirm_action),
            onConfirm = { confirmReset = false; onReset() },
            onDismiss = { confirmReset = false },
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
    ) {
        item {
            BasicsCard(stringResource(R.string.basics_clicks_title)) {
                GroupCard {
                    DirectionTableRow(
                        direction = RotationDirection.CLOCKWISE,
                        primary = stringResource(R.string.basics_clicks_row_cw_primary),
                        secondary1 = stringResource(R.string.basics_clicks_row_cw_secondary_1),
                        secondary2 = stringResource(R.string.basics_clicks_row_cw_secondary_2),
                    )
                    RowDivider()
                    DirectionTableRow(
                        direction = RotationDirection.COUNTER_CLOCKWISE,
                        primary = stringResource(R.string.basics_clicks_row_ccw_primary),
                        secondary1 = stringResource(R.string.basics_clicks_row_ccw_secondary_1),
                        secondary2 = stringResource(R.string.basics_clicks_row_ccw_secondary_2),
                    )
                }
                Text(stringResource(R.string.basics_clicks_body_1), style = type.body, color = colors.ink)
                Text(stringResource(R.string.basics_clicks_body_2), style = type.body, color = colors.ink)
                Text(stringResource(R.string.basics_clicks_body_3), style = type.body, color = colors.ink)
                Text(stringResource(R.string.basics_clicks_body_4), style = type.body, color = colors.ink)
            }
        }
        item {
            BasicsCard(stringResource(R.string.basics_order_title)) {
                val steps = listOf(
                    R.string.basics_order_step_1, if (air) R.string.basics_order_step_2_air else R.string.basics_order_step_2, R.string.basics_order_step_3,
                    R.string.basics_order_step_4, R.string.basics_order_step_5, R.string.basics_order_step_6,
                )
                steps.forEachIndexed { i, resId ->
                    Text("${i + 1}. ${stringResource(resId)}", style = type.body, color = colors.ink)
                }
                Text(stringResource(if (air) R.string.basics_order_footer_air else R.string.basics_order_footer), style = type.rowHint, color = colors.dim)
            }
        }
        item {
            BasicsCard(stringResource(R.string.basics_sag_title)) {
                Text(stringResource(R.string.basics_sag_fork), style = type.body, color = colors.ink)
                Text(stringResource(if (air) R.string.basics_sag_shock_air else R.string.basics_sag_shock), style = type.body, color = colors.ink)
                Text(stringResource(R.string.basics_sag_footer), style = type.rowHint, color = colors.dim)
            }
        }
        item {
            BasicsCard(stringResource(R.string.basics_targets_title)) {
                GroupCard {
                    SAG_TARGETS.forEachIndexed { index, (labelRes, percent, isFork) ->
                        if (index > 0) RowDivider()
                        val travel = if (isFork) fork.travelMm.toDouble() else shock.strokeMm
                        val step = if (isFork) 1.0 else 0.5
                        val mm = roundToStep(percent / 100.0 * travel, step)
                        val label = if (air && labelRes == R.string.basics_targets_row_6_label) R.string.basics_targets_row_6_label_air else labelRes
                        TwoColumnRow(
                            stringResource(label),
                            stringResource(R.string.basics_targets_value, formatStepValue(mm, step, currentLocale()), percent),
                        )
                    }
                }
                // Fox's sag recommendation ("…am Coil-Dämpfer") is only quoted with a Fox part and a coil shock.
                val foxOnBike = traits.foxOnBike && !air
                Text(
                    stringResource(if (foxOnBike) R.string.basics_targets_footer else R.string.basics_targets_footer_generic),
                    style = type.rowHint,
                    color = colors.dim,
                )
            }
        }
        item {
            BasicsCard(stringResource(R.string.basics_temp_title)) {
                Text(stringResource(R.string.basics_temp_setup), style = type.body, color = colors.ink)
                // "Stahlfeder hinten bleibt konstant" only where the shock has a steel spring.
                val bullets = listOfNotNull(
                    R.string.basics_temp_bullet_1, R.string.basics_temp_bullet_2,
                    R.string.basics_temp_bullet_3.takeUnless { air }, R.string.basics_temp_bullet_4,
                )
                bullets.forEach { resId -> Text("• ${stringResource(resId)}", style = type.body, color = colors.ink) }
                Text(stringResource(R.string.basics_temp_footer), style = type.rowHint, color = colors.dim)
            }
        }
        item {
            BasicsCard(stringResource(R.string.basics_compression_title)) {
                Text(stringResource(if (air) R.string.basics_compression_body_air else R.string.basics_compression_body), style = type.body, color = colors.ink)
            }
        }
        if (bike.factorySpec.isNotEmpty()) {
            item {
                BasicsCard(stringResource(R.string.basics_factory_title)) {
                    GroupCard {
                        bike.factorySpec.forEachIndexed { index, (labelRes, valueRes) ->
                            if (index > 0) RowDivider()
                            TwoColumnRow(stringResource(labelRes), stringResource(valueRes))
                        }
                    }
                    Text(stringResource(R.string.basics_factory_footer), style = type.rowHint, color = colors.dim)
                }
            }
        }
        item {
            BasicsCard(stringResource(R.string.basics_ranges_title)) {
                val gabel = stringResource(R.string.prefix_gabel)
                val daempfer = stringResource(R.string.prefix_daempfer)
                val lsc = stringResource(R.string.label_lsc)
                val hsc = stringResource(R.string.label_hsc)
                val lsr = stringResource(R.string.label_lsr)
                val hsr = stringResource(R.string.label_hsr)
                val rebound = stringResource(R.string.label_rebound)
                val preloadLabel = stringResource(R.string.basics_ranges_preload_label)
                val preloadRange = stringResource(shock.preloadRangeResId)
                val postLabel = stringResource(R.string.basics_ranges_post_label)
                val postRange = bike.dropper?.let { stringResource(it.rangeResId) }

                val unpublished = stringResource(R.string.basics_ranges_unpublished)
                fun range(max: Int?) = max?.toString() ?: unpublished

                val rows = buildList {
                    add("$gabel $lsc" to range(fork.lscMax))
                    if (fork.hasHsc) add("$gabel $hsc" to range(fork.hscMax))
                    if (fork.reboundMode == ReboundMode.SPLIT) {
                        add("$gabel $lsr" to range(fork.reboundMax))
                        if (fork.hasHsr) add("$gabel $hsr" to range(fork.hsrMax))
                    } else {
                        add("$gabel $rebound" to range(fork.reboundMax))
                    }
                    add("$daempfer $lsc" to range(shock.lscMax))
                    if (shock.hasHsc) add("$daempfer $hsc" to range(shock.hscMax))
                    if (shock.reboundMode == ReboundMode.SPLIT) {
                        add("$daempfer $lsr" to range(shock.reboundMax))
                        if (shock.hasHsr) add("$daempfer $hsr" to range(shock.hsrMax))
                    } else {
                        add("$daempfer $rebound" to range(shock.reboundMax))
                    }
                    if (!air) add(preloadLabel to preloadRange)
                    postRange?.let { add(postLabel to it) }
                }
                GroupCard {
                    rows.forEachIndexed { index, (label, value) ->
                        if (index > 0) RowDivider()
                        TwoColumnRow(label, value)
                    }
                }
                Text(stringResource(R.string.basics_ranges_footer), style = type.rowHint, color = colors.dim)
            }
        }
        item {
            BasicsCard(stringResource(R.string.basics_language_title)) {
                GroupCard {
                    AppLanguage.entries.forEachIndexed { index, option ->
                        if (index > 0) RowDivider()
                        LanguageRow(
                            label = stringResource(option.labelResId),
                            selected = option == language,
                            onClick = { if (option != language) onLanguageChange(option) },
                        )
                    }
                }
            }
        }
        item {
            BasicsCard(stringResource(R.string.backup_title)) { backup() }
        }
        item {
            BasicsCard(stringResource(R.string.basics_app_title)) {
                AppUpdateSection(updates)
            }
        }
        item {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.hit)
                    .clickable(onClickLabel = stringResource(R.string.reset_button), onClick = { confirmReset = true })
                    .padding(vertical = 14.dp),
            ) {
                Text(text = stringResource(R.string.reset_button), style = type.rowLabel, color = colors.ink)
            }
        }
        item {
            Text(
                text = stringResource(R.string.basics_persistence_note),
                style = type.rowHint,
                color = colors.dim,
            )
        }
    }
}

@Composable
private fun BasicsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = type.groupHeading, color = colors.ink)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

private val AppLanguage.labelResId: Int
    get() = when (this) {
        AppLanguage.SYSTEM -> R.string.language_system
        AppLanguage.ENGLISH -> R.string.language_english
        AppLanguage.GERMAN -> R.string.language_german
    }

/** One selectable language; the chosen one carries a check mark. */
@Composable
private fun LanguageRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    val selectedText = stringResource(R.string.language_selected)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { if (selected) stateDescription = selectedText }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(text = label, style = type.rowLabel, color = colors.ink, modifier = Modifier.weight(1f))
        if (selected) Text(text = "✓", style = type.rowLabel, color = colors.ink)
    }
}

/** Icon-in-first-column table row for the Basics "Drehrichtung und Zählweise" card (Change 01 §7). */
@Composable
private fun DirectionTableRow(direction: RotationDirection, primary: String, secondary1: String, secondary2: String) {
    val colors = AppTheme.colors
    val type = AppTheme.type
    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        RotationIcon(direction = direction, tint = colors.ink, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(text = primary, style = type.rowLabel, color = colors.ink)
            Text(text = secondary1, style = type.rowHint, color = colors.dim)
            Text(text = secondary2, style = type.rowHint, color = colors.dim)
        }
    }
}
