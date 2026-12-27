package dev.suspension.app.data

import androidx.compose.ui.graphics.Color
import dev.suspension.app.R
import dev.suspension.app.ui.theme.AppColors
import kotlin.math.roundToInt

/**
 * The tuning scenarios (terrain/use). Order and index are load-bearing: they are part of the
 * persistence keys. Temperature is deliberately not a scenario — it's a global setting that
 * applies to every scenario.
 */
enum class Scenario(val index: Int, val labelResId: Int) {
    BASIS(0, R.string.scenario_basis),
    DOWNHILL(1, R.string.scenario_downhill),
    BIKEPARK(2, R.string.scenario_bikepark),
    TOUR(3, R.string.scenario_tour),
    UPHILL(4, R.string.scenario_uphill),
    ;

    companion object {
        val ordered = entries.sortedBy { it.index }
        val count = entries.size
    }
}

/** Semantic stripe colour, spec §4. */
enum class Stripe {
    COMP, REB, SPRING, NEUTRAL;

    fun color(colors: AppColors): Color = when (this) {
        COMP -> colors.comp
        REB -> colors.reb
        SPRING -> colors.spring
        NEUTRAL -> colors.neutral
    }
}

sealed class RowSpec {
    abstract val id: String
    abstract val labelResId: Int
    abstract val stripe: Stripe
    abstract val hint: TextSpec?

    /**
     * Whose figure [start] is ("Fox", "Mondraker") — the deviation then reads "… than the Fox
     * recommendation". Null = a starting value of the app (owner decision: deviation is shown
     * relative to the starting value and labelled as such).
     */
    abstract val referenceMaker: String?

    data class Stepper(
        override val id: String,
        override val labelResId: Int,
        val unitResId: Int?,
        override val stripe: Stripe,
        val step: Double,
        val max: Double?,
        /**
         * What each built-in scenario showed before phase 3 (manufacturer value + the owner's
         * former scenario offsets). Only the migration reads the offsets; since phase 3 every
         * Vorlage starts at [start] and the rider's changes are relative [Edit]s.
         */
        val defaults: List<Double>,
        override val hint: TextSpec?,
        /** e.g. fork sag: value / travelMm — shown instead of the static hint. */
        val derivedPercentDivisor: Double? = null,
        override val referenceMaker: String? = null,
        /** False = nobody knows a starting value (fork without a chart, sticker not read yet): show none, ask for it. */
        val startKnown: Boolean = true,
        /** Set when [start] was moved away from the figure at [REFERENCE_TEMP_C] to suit this riding temperature. */
        val adjustedForC: Int? = null,
        /** The figure before that adjustment; null when there was none or the hint already names it. */
        val baseValue: Double? = null,
    ) : RowSpec() {
        /** Starting value in every Vorlage: the manufacturer's figure where one exists (Basis column). */
        val start: Double get() = defaults[Scenario.BASIS.index]
    }

    data class Toggle(
        override val id: String,
        override val labelResId: Int,
        override val stripe: Stripe,
        val options: List<String>,
        val defaults: List<String>,
        override val hint: TextSpec?,
        /** Display label per stored option; options without one (e.g. "High"/"Low") show as stored. */
        val optionLabels: Map<String, Int> = emptyMap(),
        override val referenceMaker: String? = null,
    ) : RowSpec() {
        val start: String get() = defaults[Scenario.BASIS.index]
    }
}

enum class ComponentKind { FORK, SHOCK }

data class Group(val heading: TextSpec, val rows: List<RowSpec>, val component: ComponentKind? = null)

/**
 * Per-scenario offsets from the Basis value — the owner's terrain tuning (spec §6), kept as
 * offsets so they apply on top of whatever base the manufacturer chart gives for the rider's
 * weight and model. One entry per [Scenario].
 */
private val PSI_DELTAS = listOf(0.0, 4.0, 12.0, -5.0, 0.0)
private val REBOUND_DELTAS = listOf(0.0, 0.0, -1.0, 1.0, 0.0)

/** Owner's sag targets from spec §6, as fractions of travel so they carry over to other models. */
private val FORK_SAG_FRACTION = listOf(32.0, 30.0, 27.0, 34.0, 32.0).map { it / 180.0 }
private val SHOCK_SAG_FRACTION = listOf(19.5, 18.0, 17.0, 21.0, 18.0).map { it / 65.0 }

private const val LBS_PER_KG = 2.20462

/** Coil springs are sold in 25 lbs steps (Fox, RockShox). */
private const val SPRING_STEP_LBS = 25.0

private val TIRE_FRONT_BAR = listOf(1.6, 1.6, 1.75, 1.5, 1.6)
private val TIRE_REAR_BAR = listOf(1.8, 1.85, 2.0, 1.7, 1.8)

/** Owner's click values (spec §6) at the Fox ranges they were written for (Fox 38 / DHX2). */
private class ClickReference(val values: List<Double>, val refMax: Int, val lowSpeedCompression: Boolean = false)

private val FORK_LSC = ClickReference(listOf(10.0, 8.0, 8.0, 12.0, 10.0), 18, lowSpeedCompression = true)
private val FORK_HSC = ClickReference(listOf(5.0, 6.0, 4.0, 6.0, 5.0), 8)
private val FORK_LSR = ClickReference(listOf(6.0, 6.0, 5.0, 7.0, 6.0), 16)
private val FORK_HSR = ClickReference(listOf(4.0, 4.0, 3.0, 5.0, 4.0), 8)
private val SHOCK_LSC = ClickReference(listOf(8.0, 6.0, 6.0, 10.0, 4.0), 16, lowSpeedCompression = true)
private val SHOCK_HSC = ClickReference(listOf(5.0, 5.0, 4.0, 6.0, 5.0), 8)
private val SHOCK_LSR = ClickReference(listOf(7.0, 7.0, 6.0, 8.0, 7.0), 16)
private val SHOCK_HSR = ClickReference(listOf(4.0, 4.0, 3.0, 5.0, 4.0), 8)

/** Upper end of an adjuster; without a published total only closed (0) is a known stop. */
private fun upper(max: Int?): Double = max?.toDouble() ?: Double.MAX_VALUE

/**
 * The owner's clicks, scaled to this model's range and shifted for the riding temperature.
 * Without a published range there is nothing to scale to: the clicks apply as they are.
 */
private fun clicks(reference: ClickReference, newMax: Int?, tempC: Int): List<Double> {
    val range = newMax ?: reference.refMax
    val shift = TemperatureModel.clickShift(tempC, reference.lowSpeedCompression, range.toDouble() / reference.refMax)
    return reference.values.map { (remapClick(it, reference.refMax, range) + shift).coerceIn(0.0, upper(newMax)) }
}

/** Manufacturer rebound chart + the owner's per-scenario offsets, shifted for temperature. */
private fun chartRebound(chartValue: Double, max: Int?, refMax: Int, tempC: Int): List<Double> {
    val shift = TemperatureModel.clickShift(tempC, lowSpeedCompression = false, rangeScale = (max ?: refMax).toDouble() / refMax)
    return REBOUND_DELTAS.map { (chartValue + it + shift).coerceIn(0.0, upper(max)) }
}

/** The owner's per-scenario offsets around a manufacturer figure for one circuit, shifted for temperature. */
private fun chartClicks(chartValue: Int, reference: ClickReference, max: Int?, tempC: Int): List<Double> {
    val shift = TemperatureModel.clickShift(tempC, reference.lowSpeedCompression, (max ?: reference.refMax).toDouble() / reference.refMax)
    val basis = reference.values[Scenario.BASIS.index]
    return reference.values.map { (chartValue + (it - basis) + shift).coerceIn(0.0, upper(max)) }
}

private fun sagDefaults(fractions: List<Double>, travelMm: Double, step: Double): List<Double> =
    fractions.map { roundToStep(it * travelMm, step) }

/**
 * Builds the Setup rows from the selected fork/shock, the rider weight, the riding temperature
 * and the bike profile. Bases come from the manufacturer's chart where one exists; scenario
 * offsets are the owner's. Values are starting points, not manufacturer guarantees.
 *
 * Damping depends on the spring, so its starts follow the rider's own spring setting: fork rebound
 * the air pressure, shock clicks the installed coil (pass the Vorlage's `edits`). The spring row
 * itself keeps the stock value as its start, and the rider's own clicks stay relative edits on top.
 */
object ScenarioData {

    /**
     * Air shock: no maker publishes a pressure chart (RockShox: set by sag, frame maker first), so the
     * start is the app's rule of thumb — rider weight with gear in lbs, rounded to 5 psi — shown as
     * "Startwert" and corrected for the riding temperature like the fork.
     */
    private fun airPressureRow(weightKg: Double, tempC: Int): RowSpec.Stepper {
        val basePsi = roundToStep(weightKg * LBS_PER_KG, 5.0)
        val fill = roundToStep(TemperatureModel.fillPressure(basePsi, tempC, TemperatureModel.ATMOSPHERE_PSI), 1.0)
        val hint = if (tempC == REFERENCE_TEMP_C) {
            TextSpec.Format(R.string.hint_s_psi_air, listOf(basePsi.roundToInt()))
        } else {
            TextSpec.Format(R.string.hint_s_psi_air_temp, listOf(basePsi.roundToInt(), tempC))
        }
        return RowSpec.Stepper(
            id = "s_psi", labelResId = R.string.label_f_psi, unitResId = R.string.unit_psi,
            stripe = Stripe.SPRING, step = 5.0, max = null,
            defaults = List(Scenario.count) { fill }, hint = hint,
        )
    }

    /**
     * Marks the rows whose start the riding temperature moved, by comparing with the same group at
     * the baseline: a corrected figure is the app's, no longer the manufacturer's.
     */
    private fun markAdjusted(tempC: Int, build: (Int) -> Group): Group {
        val group = build(tempC)
        if (tempC == REFERENCE_TEMP_C) return group
        val base = build(REFERENCE_TEMP_C).rows.associateBy { it.id }
        return group.copy(rows = group.rows.map { row ->
            val baseStart = (base[row.id] as? RowSpec.Stepper)?.start
            if (row !is RowSpec.Stepper || !row.startKnown || baseStart == null || baseStart == row.start) row
            // Pressure hints already spell out the target at riding temperature.
            else row.copy(adjustedForC = tempC, baseValue = baseStart.takeIf { Deviation.isDamping(row) })
        })
    }

    fun buildForkGroup(fork: ForkModel, weightKg: Double, tempC: Int, edits: Map<String, Edit> = emptyMap()): Group =
        markAdjusted(tempC) { forkGroup(fork, weightKg, it, edits) }

    private fun forkGroup(fork: ForkModel, weightKg: Double, tempC: Int, edits: Map<String, Edit>): Group {
        val bracket = WeightBrackets.indexFor(weightKg)
        val (kgLow, kgHigh) = WeightBrackets.kgRange(bracket)
        val source = fork.chartSource.orEmpty()
        val atBaseline = tempC == REFERENCE_TEMP_C

        // Beyond the printed table the closest row is a starting point, not the maker's figure for this rider.
        val covered = WeightBrackets.isCovered(weightKg)
        val (tableLow, tableHigh) = WeightBrackets.coveredKg
        val knownPsi = fork.pressureChart?.valueFor(weightKg) ?: fork.baselinePsi
        val basePsi = knownPsi ?: 0.0
        val maxPsi = fork.maxPressurePsi
        val psiDefaults = PSI_DELTAS.map { delta ->
            if (knownPsi == null) return@map 0.0
            val fill = TemperatureModel.fillPressure(basePsi + delta, tempC, TemperatureModel.ATMOSPHERE_PSI)
            roundToStep(fill, 1.0).coerceIn(0.0, maxPsi ?: Double.MAX_VALUE)
        }
        val range = fork.pressureRanges?.rowFor(weightKg)
        val psiHint = when {
            range != null && (atBaseline || knownPsi == null) -> {
                val args = listOf(source, range.kg.first, range.kg.last, range.mainPsi.first, range.mainPsi.last)
                if (range.rampUpPsi == null) {
                    TextSpec.Format(if (knownPsi == null) R.string.hint_f_psi_one_range_unknown else R.string.hint_f_psi_one_range, args)
                } else {
                    TextSpec.Format(
                        if (knownPsi == null) R.string.hint_f_psi_range_unknown else R.string.hint_f_psi_range,
                        args + listOf(range.rampUpPsi.first, range.rampUpPsi.last),
                    )
                }
            }
            knownPsi == null -> TextSpec.Res(R.string.hint_f_psi_unknown)
            fork.pressureChart != null && !covered && atBaseline ->
                TextSpec.Format(R.string.hint_f_psi_uncovered, listOf(source, tableLow, tableHigh, basePsi.roundToInt()))
            fork.pressureChart != null && !covered ->
                TextSpec.Format(R.string.hint_f_psi_uncovered_temp, listOf(source, tableLow, tableHigh, basePsi.roundToInt(), tempC))
            // The maker's documents disagree on the limit: point to the fork itself, never print a number.
            fork.pressureChart != null && maxPsi == null && atBaseline ->
                TextSpec.Format(R.string.hint_f_psi_chart_no_max, listOf(source, kgLow, kgHigh, basePsi.roundToInt()))
            fork.pressureChart != null && maxPsi == null ->
                TextSpec.Format(R.string.hint_f_psi_chart_no_max_temp, listOf(source, kgLow, kgHigh, basePsi.roundToInt(), tempC))
            fork.pressureChart != null && atBaseline ->
                TextSpec.Format(R.string.hint_f_psi_chart, listOf(source, kgLow, kgHigh, basePsi.roundToInt(), (maxPsi ?: 0.0).roundToInt()))
            fork.pressureChart != null ->
                TextSpec.Format(R.string.hint_f_psi_chart_temp, listOf(source, kgLow, kgHigh, basePsi.roundToInt(), (maxPsi ?: 0.0).roundToInt(), tempC))
            atBaseline -> TextSpec.Res(R.string.hint_f_psi_decal)
            else -> TextSpec.Format(R.string.hint_f_psi_decal_temp, listOf(tempC))
        }

        val spacerHint = if (fork.spacersStock != null && fork.spacersMax != null) {
            TextSpec.Format(R.string.hint_f_sp_known, listOf(fork.spacersStock, fork.spacersMax))
        } else {
            TextSpec.Res(R.string.hint_f_sp_generic)
        }

        val psiRow = RowSpec.Stepper(
            id = "f_psi", labelResId = R.string.label_f_psi, unitResId = R.string.unit_psi,
            stripe = Stripe.SPRING, step = 1.0, max = maxPsi, defaults = psiDefaults, hint = psiHint,
            referenceMaker = fork.chartSource.takeIf { fork.pressureChart != null && covered },
            startKnown = knownPsi != null,
        )
        // Fox: "Use your air pressure to find your rebound setting" — the rider's own pressure picks the row.
        val psiDelta = RowValues.stepper(psiRow, edits[psiRow.id]) - psiRow.start
        val ownPsi = (basePsi + psiDelta).takeIf { fork.pressureChart != null && psiDelta != 0.0 }
        val chartRow = ownPsi?.let { fork.pressureChart?.rowClosestTo(it) } ?: bracket
        // The table's row comes from the rider's own pressure or, without one, from a covered weight.
        val reboundFromTable = if (ownPsi != null) fork.pressureChart!!.values.let { ownPsi in it.min()..it.max() } else covered
        fun reboundHint(value: Double, byWeight: Int, byPressure: Int, generic: Int) = when {
            !reboundFromTable -> TextSpec.Res(generic)
            ownPsi != null -> TextSpec.Format(byPressure, listOf(source, ownPsi.roundToInt(), value.roundToInt()))
            else -> TextSpec.Format(byWeight, listOf(source, kgLow, kgHigh, value.roundToInt()))
        }

        val rows = buildList<RowSpec> {
            add(psiRow)
            add(
                RowSpec.Stepper(
                    id = "f_sp", labelResId = R.string.label_f_sp, unitResId = R.string.unit_stk,
                    stripe = Stripe.SPRING, step = 1.0, max = fork.spacersMax?.toDouble(),
                    defaults = List(Scenario.count) { (fork.spacersStock ?: 1).toDouble() }, hint = spacerHint,
                    referenceMaker = fork.chartSource.takeIf { fork.spacersStock != null },
                ),
            )
            add(
                RowSpec.Stepper(
                    id = "f_sag", labelResId = R.string.label_sag, unitResId = R.string.unit_mm,
                    stripe = Stripe.SPRING, step = 1.0, max = fork.travelMm.toDouble(),
                    defaults = sagDefaults(FORK_SAG_FRACTION, fork.travelMm.toDouble(), 1.0),
                    hint = null, derivedPercentDivisor = fork.travelMm.toDouble(),
                ),
            )
            add(
                RowSpec.Stepper(
                    id = "f_lsc", labelResId = R.string.label_lsc, unitResId = null,
                    stripe = Stripe.COMP, step = 1.0, max = fork.lscMax?.toDouble(),
                    // The maker's own start is taken as printed, never scaled to the range.
                    defaults = fork.lscStart?.let { chartClicks(it, FORK_LSC, fork.lscMax, tempC) } ?: clicks(FORK_LSC, fork.lscMax, tempC),
                    hint = TextSpec.Res(R.string.hint_f_lsc),
                    referenceMaker = fork.chartSource.takeIf { fork.lscStart != null },
                ),
            )
            if (fork.hasHsc) {
                add(
                    RowSpec.Stepper(
                        id = "f_hsc", labelResId = R.string.label_hsc, unitResId = null,
                        stripe = Stripe.COMP, step = 1.0, max = fork.hscMax?.toDouble(),
                        defaults = fork.hscStart?.let { chartClicks(it, FORK_HSC, fork.hscMax, tempC) } ?: clicks(FORK_HSC, fork.hscMax, tempC),
                        hint = TextSpec.Res(R.string.hint_f_hsc),
                        referenceMaker = fork.chartSource.takeIf { fork.hscStart != null },
                    ),
                )
            }
            if (fork.reboundMode == ReboundMode.SPLIT) {
                val lsrChart = fork.lsrChart
                add(
                    RowSpec.Stepper(
                        id = "f_lsr", labelResId = R.string.label_lsr, unitResId = null,
                        stripe = Stripe.REB, step = 1.0, max = fork.reboundMax?.toDouble(),
                        defaults = if (lsrChart != null) {
                            chartRebound(lsrChart.values[chartRow], fork.reboundMax, FORK_LSR.refMax, tempC)
                        } else {
                            clicks(FORK_LSR, fork.reboundMax, tempC)
                        },
                        hint = if (lsrChart != null) {
                            reboundHint(lsrChart.values[chartRow], R.string.hint_f_lsr_chart, R.string.hint_f_lsr_chart_psi, R.string.hint_f_lsr)
                        } else {
                            TextSpec.Res(R.string.hint_f_lsr)
                        },
                        referenceMaker = fork.chartSource.takeIf { lsrChart != null && reboundFromTable },
                    ),
                )
                if (fork.hasHsr) {
                    val hsrChart = fork.hsrChart
                    add(
                        RowSpec.Stepper(
                            id = "f_hsr", labelResId = R.string.label_hsr, unitResId = null,
                            stripe = Stripe.REB, step = 1.0, max = fork.hsrMax?.toDouble(),
                            defaults = if (hsrChart != null) {
                                chartRebound(hsrChart.values[chartRow], fork.hsrMax, FORK_HSR.refMax, tempC)
                            } else {
                                clicks(FORK_HSR, fork.hsrMax, tempC)
                            },
                            hint = if (hsrChart != null) {
                                reboundHint(hsrChart.values[chartRow], R.string.hint_f_hsr_chart, R.string.hint_f_hsr_chart_psi, R.string.hint_f_hsr)
                            } else {
                                TextSpec.Res(R.string.hint_f_hsr)
                            },
                            referenceMaker = fork.chartSource.takeIf { hsrChart != null && reboundFromTable },
                        ),
                    )
                }
            } else {
                add(
                    RowSpec.Stepper(
                        id = "f_reb", labelResId = R.string.label_rebound, unitResId = null,
                        stripe = Stripe.REB, step = 1.0, max = fork.reboundMax?.toDouble(),
                        defaults = clicks(FORK_LSR, fork.reboundMax, tempC), hint = TextSpec.Res(R.string.hint_f_reb_single),
                    ),
                )
            }
        }

        return Group(
            heading = TextSpec.Format(R.string.group_fork_template, listOf(fork.displayName, fork.travelMm)),
            rows = rows,
            component = ComponentKind.FORK,
        )
    }

    /**
     * [ebike]: whether the bike has a motor (hint wording); defaults to what the frame profile knows.
     * Air shocks get a pressure row instead of spring rate and preload.
     */
    fun buildShockGroup(
        shock: ShockModel,
        weightKg: Double,
        tempC: Int,
        bike: BikeProfile,
        ebike: Boolean = Trait.EBIKE_BOSCH in bike.equipment || Trait.EBIKE in bike.equipment,
        edits: Map<String, Edit> = emptyMap(),
    ): Group = markAdjusted(tempC) { shockGroup(shock, weightKg, it, bike, ebike, edits) }

    private fun shockGroup(shock: ShockModel, weightKg: Double, tempC: Int, bike: BikeProfile, ebike: Boolean, edits: Map<String, Edit>): Group {
        val installedLbs = shock.customSpringLbs ?: bike.stockSpringLbs
        val recommendedLbs = bike.springRule?.recommendedLbs(weightKg)
        val rateHint = when {
            recommendedLbs == null -> TextSpec.Res(R.string.hint_s_rate_generic)
            shock.isCustom -> TextSpec.Format(R.string.hint_s_rate_custom, listOf(weightKg.roundToInt(), recommendedLbs.roundToInt()))
            else -> TextSpec.Format(R.string.hint_s_rate, listOf(bike.stockSpringLbs.roundToInt(), weightKg.roundToInt(), recommendedLbs.roundToInt()))
        }

        val rateRow = RowSpec.Stepper(
            id = "s_rate", labelResId = R.string.label_s_rate, unitResId = R.string.unit_lbs,
            stripe = Stripe.SPRING, step = bike.springRule?.stepLbs ?: SPRING_STEP_LBS, max = null,
            defaults = List(Scenario.count) { installedLbs }, hint = rateHint,
            // Catalog shocks run the frame maker's stock spring; the rider's own shock and app-created bikes don't.
            referenceMaker = bike.makerName.takeIf { !shock.isCustom },
        )
        // A custom shock may be prefilled from a catalog one: its clicks aren't that model's.
        val fittedLbs = RowValues.stepper(rateRow, edits[rateRow.id])
        val damping = shock.dampingChart?.takeIf { !shock.isCustom && !shock.isAir }?.rowFor(fittedLbs)
        fun rangeHint(id: Int, row: SpringChartRow, clicks: IntRange) =
            TextSpec.Format(id, listOf(shock.maker.orEmpty(), row.lbs.roundToInt(), clicks.first, clicks.last))
        val dampingMaker = shock.maker.takeIf { damping != null && shock.dampingChart?.covers(fittedLbs) == true }

        val rows = buildList<RowSpec> {
            if (shock.isAir) {
                add(airPressureRow(weightKg, tempC))
            } else {
            add(rateRow)
            add(
                RowSpec.Stepper(
                    id = "s_pre", labelResId = R.string.label_s_pre, unitResId = R.string.unit_klicks,
                    stripe = Stripe.SPRING, step = 1.0, max = 26.0,
                    defaults = listOf(8.0, 10.0, 10.0, 6.0, 8.0), hint = TextSpec.Res(shock.preloadHintResId),
                    // Fox coil manual: 8 clicks from no play — the Basis value. Other shocks: app start value.
                    referenceMaker = shock.maker.takeIf { shock.preloadHintResId == R.string.hint_s_pre_fox },
                ),
            )
            }
            add(
                RowSpec.Stepper(
                    id = "s_sag", labelResId = R.string.label_sag, unitResId = R.string.unit_mm,
                    stripe = Stripe.SPRING, step = 0.5, max = shock.strokeMm,
                    defaults = sagDefaults(SHOCK_SAG_FRACTION, shock.strokeMm, 0.5),
                    hint = null, derivedPercentDivisor = shock.strokeMm,
                ),
            )
            add(
                RowSpec.Stepper(
                    id = "s_lsc", labelResId = R.string.label_lsc, unitResId = null,
                    stripe = Stripe.COMP, step = 1.0, max = shock.lscMax?.toDouble(),
                    // Fox prints a range for compression; the start is its more open end.
                    defaults = damping?.let { chartClicks(it.lsc.last, SHOCK_LSC, shock.lscMax, tempC) }
                        ?: clicks(SHOCK_LSC, shock.lscMax, tempC),
                    // "Einsacken unter Motorlast" only where the app knows there is a motor.
                    hint = damping?.let { rangeHint(if (ebike) R.string.hint_s_lsc_chart else R.string.hint_s_lsc_generic_chart, it, it.lsc) }
                        ?: TextSpec.Res(if (ebike) R.string.hint_s_lsc else R.string.hint_s_lsc_generic),
                    referenceMaker = dampingMaker,
                ),
            )
            if (shock.hasHsc) {
                add(
                    RowSpec.Stepper(
                        id = "s_hsc", labelResId = R.string.label_hsc, unitResId = null,
                        stripe = Stripe.COMP, step = 1.0, max = shock.hscMax?.toDouble(),
                        defaults = damping?.let { chartClicks(it.hsc.last, SHOCK_HSC, shock.hscMax, tempC) }
                            ?: clicks(SHOCK_HSC, shock.hscMax, tempC),
                        hint = damping?.let { rangeHint(R.string.hint_s_hsc_chart, it, it.hsc) } ?: TextSpec.Res(R.string.hint_s_hsc),
                        referenceMaker = dampingMaker,
                    ),
                )
            }
            if (shock.reboundMode == ReboundMode.SPLIT) {
                add(
                    RowSpec.Stepper(
                        id = "s_lsr", labelResId = R.string.label_lsr, unitResId = null,
                        stripe = Stripe.REB, step = 1.0, max = shock.reboundMax?.toDouble(),
                        defaults = damping?.let { chartClicks(it.lsr, SHOCK_LSR, shock.reboundMax, tempC) }
                            ?: clicks(SHOCK_LSR, shock.reboundMax, tempC),
                        // With no HSR knob this one adjuster covers landings too.
                        hint = when {
                            damping != null && !shock.hasHsr -> TextSpec.Format(
                                R.string.hint_s_reb_single_chart,
                                listOf(shock.maker.orEmpty(), damping.lbs.roundToInt(), damping.lsr),
                            )
                            !shock.hasHsr -> TextSpec.Res(R.string.hint_s_reb_single)
                            damping != null -> TextSpec.Format(
                                R.string.hint_s_lsr_chart,
                                listOf(shock.maker.orEmpty(), damping.lbs.roundToInt(), damping.lsr),
                            )
                            else -> TextSpec.Res(R.string.hint_s_lsr)
                        },
                        referenceMaker = dampingMaker,
                    ),
                )
                if (shock.hasHsr) {
                    add(
                        RowSpec.Stepper(
                            id = "s_hsr", labelResId = R.string.label_hsr, unitResId = null,
                            stripe = Stripe.REB, step = 1.0, max = shock.hsrMax?.toDouble(),
                            defaults = damping?.hsr?.let { chartClicks(it, SHOCK_HSR, shock.hsrMax, tempC) }
                                ?: clicks(SHOCK_HSR, shock.hsrMax, tempC),
                            hint = damping?.hsr?.let { TextSpec.Format(R.string.hint_s_hsr_chart, listOf(shock.maker.orEmpty(), damping.lbs.roundToInt(), it)) }
                                ?: TextSpec.Res(R.string.hint_s_hsr),
                            referenceMaker = dampingMaker.takeIf { damping?.hsr != null },
                        ),
                    )
                }
            } else {
                add(
                    RowSpec.Stepper(
                        id = "s_reb", labelResId = R.string.label_rebound, unitResId = null,
                        stripe = Stripe.REB, step = 1.0, max = shock.reboundMax?.toDouble(),
                        defaults = clicks(SHOCK_LSR, shock.reboundMax, tempC), hint = TextSpec.Res(R.string.hint_s_reb_single),
                    ),
                )
            }
            if (shock.hasClimbLever) {
                add(
                    RowSpec.Toggle(
                        id = "s_cs", labelResId = R.string.label_s_cs, stripe = Stripe.SPRING,
                        options = listOf("Offen", "Firm"),
                        // Stored values stay German (rollback-safe); only the label is translated.
                        optionLabels = mapOf("Offen" to R.string.option_climb_open, "Firm" to R.string.option_climb_firm),
                        defaults = listOf("Offen", "Offen", "Offen", "Offen", "Firm"),
                        hint = TextSpec.Res(R.string.hint_s_cs),
                    ),
                )
            }
        }

        return Group(
            heading = TextSpec.Format(R.string.group_shock_template, listOf(shock.displayName, shock.eyeToEyeMm, TextSpec.Decimal(shock.strokeMm, 0.5))),
            rows = rows,
            component = ComponentKind.SHOCK,
        )
    }

    fun buildTiresGroup(bike: BikeProfile, tempC: Int): Group = markAdjusted(tempC) { tiresGroup(bike, it) }

    private fun tiresGroup(bike: BikeProfile, tempC: Int): Group {
        fun fill(targets: List<Double>) =
            targets.map { roundToStep(TemperatureModel.fillPressure(it, tempC, TemperatureModel.ATMOSPHERE_BAR), 0.05) }

        val atBaseline = tempC == REFERENCE_TEMP_C
        val frontHint = if (atBaseline) {
            null
        } else {
            TextSpec.Format(R.string.hint_t_temp, listOf(tempC, TextSpec.Decimal(TIRE_FRONT_BAR.first(), 0.05)))
        }
        val rearHint = when {
            atBaseline -> bike.rearTyreHintResId?.let { TextSpec.Res(it) }
            bike.rearTyreHintResId != null ->
                TextSpec.Format(R.string.hint_t_r_temp, listOf(tempC, TextSpec.Decimal(TIRE_REAR_BAR.first(), 0.05)))
            else -> TextSpec.Format(R.string.hint_t_temp, listOf(tempC, TextSpec.Decimal(TIRE_REAR_BAR.first(), 0.05)))
        }

        return Group(
            heading = TextSpec.Res(R.string.group_tires),
            rows = listOf(
                RowSpec.Stepper(
                    id = "t_f", labelResId = R.string.label_t_f, unitResId = R.string.unit_bar,
                    stripe = Stripe.NEUTRAL, step = 0.05, max = null,
                    defaults = fill(TIRE_FRONT_BAR), hint = frontHint,
                ),
                RowSpec.Stepper(
                    id = "t_r", labelResId = R.string.label_t_r, unitResId = R.string.unit_bar,
                    stripe = Stripe.NEUTRAL, step = 0.05, max = null,
                    defaults = fill(TIRE_REAR_BAR), hint = rearHint,
                ),
            ),
        )
    }

    /** Null when the bike has neither a flip chip nor an air-sprung dropper to track. */
    fun buildFrameGroup(bike: BikeProfile): Group? {
        val rows = buildList<RowSpec> {
            bike.flipChip?.let { chip ->
                add(
                    RowSpec.Toggle(
                        id = "chip", labelResId = R.string.label_chip, stripe = Stripe.NEUTRAL,
                        options = chip.options, defaults = chip.defaults, hint = TextSpec.Res(chip.hintResId),
                    ),
                )
            }
            bike.dropper?.let { post ->
                add(
                    RowSpec.Stepper(
                        id = "post", labelResId = R.string.label_post, unitResId = R.string.unit_psi,
                        stripe = Stripe.SPRING, step = post.stepPsi, max = post.maxPsi,
                        defaults = List(Scenario.count) { post.defaultPsi }, hint = TextSpec.Res(post.hintResId),
                    ),
                )
            }
        }
        return if (rows.isEmpty()) null else Group(heading = TextSpec.Res(R.string.group_frame), rows = rows)
    }
}
