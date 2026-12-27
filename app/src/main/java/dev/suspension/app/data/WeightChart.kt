package dev.suspension.app.data

import kotlin.math.abs
import kotlin.math.floor

/**
 * Rider-weight brackets exactly as printed in Fox's fork manuals and on the lower-leg decal:
 * 13 rows of 10 lb, 120–130 lb … 240–250 lb. Looking values up per bracket (instead of
 * interpolating) means the app shows the same number the rider reads on the fork.
 */
object WeightBrackets {
    const val COUNT = 13
    private const val START_LB = 120.0
    private const val STEP_LB = 10.0
    private const val LB_PER_KG = 2.20462262

    /** Kilogram labels as Fox prints them next to the pound ranges. */
    private val KG_RANGES = listOf(
        54 to 59, 59 to 64, 64 to 68, 68 to 73, 73 to 77, 77 to 82, 82 to 86,
        86 to 91, 91 to 95, 95 to 100, 100 to 104, 104 to 109, 109 to 113,
    )

    /** Out-of-table weights clamp to the first/last row — Fox gives no values beyond 54–113 kg. */
    fun indexFor(weightKg: Double): Int =
        floor((weightKg * LB_PER_KG - START_LB) / STEP_LB).toInt().coerceIn(0, COUNT - 1)

    fun kgRange(index: Int): Pair<Int, Int> = KG_RANGES[index]

    /** Whether the printed table has a row for this weight, by its kilogram labels (54–113 kg). */
    fun isCovered(weightKg: Double): Boolean = weightKg >= KG_RANGES.first().first && weightKg <= KG_RANGES.last().second

    val coveredKg: Pair<Int, Int> get() = KG_RANGES.first().first to KG_RANGES.last().second
}

/** One value per [WeightBrackets] row, e.g. air pressure or rebound clicks. */
data class WeightChart(val values: List<Double>) {
    init {
        require(values.size == WeightBrackets.COUNT) { "WeightChart needs ${WeightBrackets.COUNT} rows, got ${values.size}" }
    }

    fun valueFor(weightKg: Double): Double = values[WeightBrackets.indexFor(weightKg)]

    /** Row whose value is closest to [value] — e.g. the pressure row matching what is in the fork. */
    fun rowClosestTo(value: Double): Int = values.indices.minBy { abs(values[it] - value) }
}

/**
 * One row of a maker's table that prints pressure ranges (Öhlins: two air chambers, Fox 40: one). Shown as
 * printed and never averaged: a single number would be the app's invention.
 */
data class PressureRangeRow(val kg: IntRange, val mainPsi: IntRange, val rampUpPsi: IntRange? = null)

/** Rows from light to heavy. A weight on the border of two rows gets the heavier one. */
data class PressureRanges(val rows: List<PressureRangeRow>) {
    /** Null = the maker prints nothing for this weight. */
    fun rowFor(weightKg: Double): PressureRangeRow? = rows.lastOrNull { weightKg >= it.kg.first && weightKg <= it.kg.last }
}

/**
 * One row of a coil shock's damping table: starting clicks from closed for a spring rate.
 * Fox prints compression as a range ("9-10").
 */
data class SpringChartRow(val lbs: Double, val lsr: Int, val lsc: IntRange, val hsc: IntRange, val hsr: Int? = null)

/** Manufacturer damping table by installed spring rate (Fox DHX2 2026: 200–725 lbs in 25 lbs rows). */
data class SpringChart(val rows: List<SpringChartRow>) {
    init {
        require(rows.isNotEmpty() && rows.zipWithNext().all { (a, b) -> a.lbs < b.lbs }) { "SpringChart rows must ascend by spring rate" }
    }

    /** Closest printed row; rates beyond the table clamp to its first/last row. */
    fun rowFor(lbs: Double): SpringChartRow = rows.minBy { abs(it.lbs - lbs) }

    /** Whether the maker printed values for this rate; beyond it [rowFor] is only the closest guess. */
    fun covers(lbs: Double): Boolean = lbs >= rows.first().lbs && lbs <= rows.last().lbs
}

/**
 * One row of an air shock's damping table: starting clicks from closed for an air pressure (Fox
 * prints either single pressures or bands). `null` = the table has no column for that adjuster.
 */
data class AirDampingRow(val psi: IntRange, val lsr: IntRange, val hsr: IntRange? = null, val lsc: IntRange? = null, val hsc: IntRange? = null)

/** Manufacturer damping table by air pressure (Fox FLOAT X, FLOAT X2). */
data class AirDampingChart(val rows: List<AirDampingRow>) {
    init {
        require(rows.isNotEmpty() && rows.zipWithNext().all { (a, b) -> a.psi.first < b.psi.first && a.psi.last <= b.psi.first }) {
            "AirDampingChart rows must ascend by pressure"
        }
    }

    /** The row that contains [psi], else the closest one; on a border the lower row, as Fox prints both ("100-120", "120-140"). */
    fun rowFor(psi: Double): AirDampingRow = rows.minBy { maxOf(it.psi.first - psi, psi - it.psi.last, 0.0) }

    /** Whether the maker printed values for this pressure. */
    fun covers(psi: Double): Boolean = psi >= rows.first().psi.first && psi <= rows.last().psi.last
}
