package dev.suspension.app.data

import dev.suspension.app.R

data class DiagnoseEntry(
    val symptomResId: Int,
    val actionResId: Int,
    val explanationResId: Int,
    val stripe: Stripe,
    /** Hand-assigned per Change 01 §6 — never derived by parsing [actionResId]'s string. */
    val direction: RotationDirection?,
    /** Shown only for bikes with these traits (motor, maker attribution, flip chip). */
    val cond: List<Cond> = emptyList(),
    /**
     * Setup rows the advice is about, with the change to try. Damping rows move one click in
     * [direction]. Empty = nothing to set in the app (parts, checks).
     */
    val targets: List<String> = emptyList(),
    /** Change for quantity rows in [targets] (tyre bar, shock psi); null for damping rows. */
    val quantityStep: Double? = null,
    /** False: [targets] are shown with their values, but no change is offered (the app corrects them itself). */
    val applicable: Boolean = true,
    /** Rows to look at first (sag, pressure, spring): shown with their value, nothing is offered to set. */
    val shows: List<String> = emptyList(),
    /** Replaces [actionResId] on bikes that lack dials it names; the first match counts. */
    val wordings: List<DiagnoseWording> = emptyList(),
)

/** [actionResId] for bikes that have none of the rows [without]. */
data class DiagnoseWording(val without: Set<String>, val actionResId: Int)

/**
 * "Gabel LSC: du stehst bei 10, probiere 9" — [proposed] is null when the dial is already at its end.
 * [profileValue]: where the app's riding profile (Downhill, Tour …) puts this row; null for the rider's own Vorlagen.
 */
data class DiagnoseSuggestion(
    val row: RowSpec.Stepper,
    val component: ComponentKind?,
    val current: Double,
    val proposed: Double?,
    val profileValue: Double? = null,
)

/** A value the advice asks to check, without a change to it. */
data class DiagnoseReading(val row: RowSpec, val component: ComponentKind?)

/**
 * Spec §9 table, in document order; `direction` per Change 01 §6. Entries that mention the motor,
 * quote Fox or name the Level RR flip chip have a neutral twin (same symptom slot, same action) for
 * other bikes, or are left out.
 */
object DiagnoseData {
    private val ebike = listOf(has(Trait.EBIKE))
    private val noEbike = listOf(lacks(Trait.EBIKE))
    private val foxFork = listOf(has(Trait.FORK_FOX))
    private val otherFork = listOf(lacks(Trait.FORK_FOX))
    private val foxShock = listOf(has(Trait.SHOCK_FOX), lacks(Trait.SHOCK_AIR))
    private val otherShock = listOf(lacks(Trait.SHOCK_FOX), lacks(Trait.SHOCK_AIR))
    private val airShock = listOf(has(Trait.SHOCK_AIR))
    private val levelChip = listOf(has(Trait.FLIP_CHIP), has(Trait.FRAME_MONDRAKER_LEVEL))

    /** No HSR means one rebound dial for everything: fork and shock can differ in that. */
    private fun reboundWordings(bothSingle: Int, shockSingle: Int, forkSingle: Int) = listOf(
        DiagnoseWording(setOf("f_hsr", "s_hsr"), bothSingle),
        DiagnoseWording(setOf("s_hsr"), shockSingle),
        DiagnoseWording(setOf("f_hsr"), forkSingle),
    )

    val entries: List<DiagnoseEntry> = listOf(
        DiagnoseEntry(R.string.diag_symptom_1, R.string.diag_action_1, R.string.diag_explanation_1, Stripe.COMP, RotationDirection.CLOCKWISE, targets = listOf("f_lsc")),
        DiagnoseEntry(R.string.diag_symptom_2, R.string.diag_action_2, R.string.diag_explanation_2, Stripe.COMP, RotationDirection.CLOCKWISE, targets = listOf("f_lsc", "s_lsc")),
        DiagnoseEntry(R.string.diag_symptom_3, R.string.diag_action_3, R.string.diag_explanation_3, Stripe.COMP, RotationDirection.COUNTER_CLOCKWISE, targets = listOf("f_lsc")),
        DiagnoseEntry(R.string.diag_symptom_4, R.string.diag_action_4, R.string.diag_explanation_4, Stripe.COMP, RotationDirection.COUNTER_CLOCKWISE, targets = listOf("f_hsc")),
        DiagnoseEntry(R.string.diag_symptom_5, R.string.diag_action_5, R.string.diag_explanation_5, Stripe.COMP, RotationDirection.COUNTER_CLOCKWISE, targets = listOf("f_hsc", "s_hsc")),
        DiagnoseEntry(R.string.diag_symptom_6, R.string.diag_action_6, R.string.diag_explanation_6, Stripe.COMP, RotationDirection.COUNTER_CLOCKWISE, targets = listOf("s_hsc")),
        DiagnoseEntry(R.string.diag_symptom_7, R.string.diag_action_7, R.string.diag_explanation_7, Stripe.COMP, RotationDirection.CLOCKWISE, ebike, targets = listOf("s_lsc")),
        DiagnoseEntry(R.string.diag_symptom_7_generic, R.string.diag_action_7, R.string.diag_explanation_7_generic, Stripe.COMP, RotationDirection.CLOCKWISE, noEbike, targets = listOf("s_lsc")),
        DiagnoseEntry(R.string.diag_symptom_8, R.string.diag_action_8, R.string.diag_explanation_8, Stripe.REB, RotationDirection.CLOCKWISE, targets = listOf("s_lsr"), wordings = listOf(DiagnoseWording(setOf("s_hsr"), R.string.diag_action_8_single))),
        DiagnoseEntry(R.string.diag_symptom_9, R.string.diag_action_9, R.string.diag_explanation_9, Stripe.REB, RotationDirection.CLOCKWISE, targets = listOf("f_hsr", "s_hsr"), wordings = reboundWordings(R.string.diag_action_9_single, R.string.diag_action_9_shock_single, R.string.diag_action_9_fork_single)),
        DiagnoseEntry(R.string.diag_symptom_10, R.string.diag_action_10, R.string.diag_explanation_10, Stripe.REB, RotationDirection.COUNTER_CLOCKWISE, targets = listOf("f_lsr", "f_hsr", "s_lsr", "s_hsr"), wordings = reboundWordings(R.string.diag_action_10_single, R.string.diag_action_10_shock_single, R.string.diag_action_10_fork_single)),
        DiagnoseEntry(R.string.diag_symptom_11, R.string.diag_action_11, R.string.diag_explanation_11, Stripe.SPRING, null, foxFork, targets = listOf("f_sp"), quantityStep = 1.0, shows = listOf("f_sag", "f_psi")),
        DiagnoseEntry(R.string.diag_symptom_11, R.string.diag_action_11, R.string.diag_explanation_11_generic, Stripe.SPRING, null, otherFork, targets = listOf("f_sp"), quantityStep = 1.0, shows = listOf("f_sag", "f_psi")),
        DiagnoseEntry(R.string.diag_symptom_12, R.string.diag_action_12, R.string.diag_explanation_12, Stripe.SPRING, null, foxShock, shows = listOf("s_rate", "s_pre", "s_sag")),
        DiagnoseEntry(R.string.diag_symptom_12, R.string.diag_action_12, R.string.diag_explanation_12_generic, Stripe.SPRING, null, otherShock, shows = listOf("s_rate", "s_pre", "s_sag")),
        DiagnoseEntry(R.string.diag_symptom_12, R.string.diag_action_11, R.string.diag_explanation_12_air, Stripe.SPRING, null, airShock, shows = listOf("s_psi", "s_sag")),
        DiagnoseEntry(R.string.diag_symptom_13, R.string.diag_action_13, R.string.diag_explanation_13, Stripe.SPRING, null, foxShock, shows = listOf("s_sag", "s_pre", "s_rate")),
        DiagnoseEntry(R.string.diag_symptom_13, R.string.diag_action_13, R.string.diag_explanation_13_generic, Stripe.SPRING, null, otherShock, shows = listOf("s_sag", "s_pre", "s_rate")),
        DiagnoseEntry(R.string.diag_symptom_13_air, R.string.diag_action_13_air, R.string.diag_explanation_13_air, Stripe.SPRING, null, airShock, targets = listOf("s_psi"), quantityStep = 5.0, shows = listOf("s_sag")),
        // Flip-chip advice and the 5 mm figure are the Level RR's geometry.
        DiagnoseEntry(R.string.diag_symptom_14, R.string.diag_action_14, R.string.diag_explanation_14, Stripe.NEUTRAL, null, levelChip, shows = listOf("chip")),
        DiagnoseEntry(R.string.diag_symptom_15, R.string.diag_action_15, R.string.diag_explanation_15, Stripe.NEUTRAL, null, levelChip, shows = listOf("chip")),
        DiagnoseEntry(R.string.diag_symptom_16, R.string.diag_action_16, R.string.diag_explanation_16, Stripe.NEUTRAL, null, targets = listOf("t_f", "t_r"), quantityStep = -0.1),
        DiagnoseEntry(R.string.diag_symptom_17, R.string.diag_action_17, R.string.diag_explanation_17, Stripe.NEUTRAL, null, shows = listOf("t_r")),
        DiagnoseEntry(R.string.diag_symptom_18, R.string.diag_action_18, R.string.diag_explanation_18, Stripe.COMP, RotationDirection.COUNTER_CLOCKWISE, targets = listOf("f_lsc", "f_hsc", "s_lsc", "s_hsc"), applicable = false, wordings = listOf(DiagnoseWording(setOf("f_hsc", "s_hsc"), R.string.diag_action_18_lsc))),
        DiagnoseEntry(R.string.diag_symptom_19, R.string.diag_action_19, R.string.diag_explanation_19, Stripe.SPRING, null, shows = listOf("f_psi")),
    )

    /**
     * Forks and shocks with a single rebound dial have one of these rows instead of LSR/HSR. Some keep it under
     * the LSR id, because the rider's values are stored with it.
     */
    private val singleRebound = mapOf(
        "f_lsr" to listOf("f_reb"), "f_hsr" to listOf("f_reb", "f_lsr"),
        "s_lsr" to listOf("s_reb"), "s_hsr" to listOf("s_reb", "s_lsr"),
    )

    fun forBike(bike: BikeTraits): List<DiagnoseEntry> = entries.filter { bike.allows(it.cond) }

    /** Only advice the rider can follow: entries about adjusters this bike lacks are left out or reworded. */
    fun forBike(bike: BikeTraits, rows: List<RowSpec>): List<DiagnoseEntry> {
        val ids = rows.map { it.id }.toSet()
        return forBike(bike).mapNotNull { entry ->
            if (entry.targets.isNotEmpty() && presentTargets(entry, ids).isEmpty()) return@mapNotNull null
            val wording = entry.wordings.firstOrNull { w -> w.without.none { it in ids } }
            if (wording == null) entry else entry.copy(actionResId = wording.actionResId)
        }
    }

    private fun presentTargets(entry: DiagnoseEntry, ids: Set<String>): List<String> =
        entry.targets.mapNotNull { id -> id.takeIf { it in ids } ?: singleRebound[id]?.firstOrNull { it in ids } }.distinct()

    /** Values of the selected Vorlage that belong to [entry] but aren't changed by it; unknown ones are left out. */
    fun readings(entry: DiagnoseEntry, groups: List<Group>): List<DiagnoseReading> {
        val rows = groups.flatMap { group -> group.rows.map { it to group.component } }
        val ids = entry.shows + if (entry.applicable) emptyList() else presentTargets(entry, rows.map { it.first.id }.toSet())
        return ids.mapNotNull { id -> rows.firstOrNull { it.first.id == id } }
            .filter { (row, _) -> row !is RowSpec.Stepper || row.startKnown }
            .map { (row, component) -> DiagnoseReading(row, component) }
    }

    /**
     * Where the rider stands on each adjuster [entry] is about, and the next value to try.
     * [profileEdits]: the riding profile of a built-in Vorlage ([PresetDefaults.editsFor]), null for own ones.
     */
    fun suggestions(
        entry: DiagnoseEntry,
        groups: List<Group>,
        edits: Map<String, Edit>,
        profileEdits: Map<String, Edit>? = null,
    ): List<DiagnoseSuggestion> {
        if (!entry.applicable) return emptyList()
        val rows = groups.flatMap { group -> group.rows.filterIsInstance<RowSpec.Stepper>().map { it to group.component } }
        return presentTargets(entry, rows.map { it.first.id }.toSet()).mapNotNull { id ->
            val (row, component) = rows.first { it.first.id == id }
            if (!row.startKnown) return@mapNotNull null
            val current = RowValues.stepper(row, edits[id])
            val next = when {
                entry.quantityStep != null -> RowValues.clamp(row, current + entry.quantityStep)
                entry.direction != null -> RotationLogic.nextValue(entry.direction, current, row.max ?: Double.MAX_VALUE)
                else -> return@mapNotNull null
            }
            DiagnoseSuggestion(
                row, component, current,
                proposed = next.takeIf { it != current },
                profileValue = profileEdits?.let { RowValues.stepper(row, it[id]) },
            )
        }
    }
}
