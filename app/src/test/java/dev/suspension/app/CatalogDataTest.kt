package dev.suspension.app

import dev.suspension.app.data.BikeProfiles
import dev.suspension.app.data.AirDampingChart
import dev.suspension.app.data.AirDampingRow
import dev.suspension.app.data.CatalogJson
import dev.suspension.app.data.ComponentCatalog
import dev.suspension.app.data.ForkModel
import dev.suspension.app.data.PressureRangeRow
import dev.suspension.app.data.PressureRanges
import dev.suspension.app.data.ReboundMode
import dev.suspension.app.data.ShockModel
import dev.suspension.app.data.SpringChart
import dev.suspension.app.data.SpringChartRow
import dev.suspension.app.data.SpringType
import dev.suspension.app.data.StockPart
import dev.suspension.app.data.WeightChart
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * The catalog lives in `catalog/catalog.json`. These tests pin every value that was verified
 * when the catalog still lived in Kotlin (so moving it changed no number) and enforce the
 * source rules: every field names a known source with a retrieval date.
 */
class CatalogDataTest {

    private val gripX2Lsr = WeightChart(listOf(9.0, 8.0, 7.0, 7.0, 7.0, 7.0, 6.0, 5.0, 4.0, 3.0, 3.0, 2.0, 1.0))
    private val gripX2Hsr = WeightChart(listOf(8.0, 7.0, 7.0, 6.0, 6.0, 5.0, 4.0, 4.0, 3.0, 2.0, 1.0, 0.0, 0.0))

    private val grip2Lsr = WeightChart(listOf(9.0, 8.0, 7.0, 7.0, 6.0, 6.0, 5.0, 4.0, 4.0, 3.0, 2.0, 2.0, 1.0))
    private val grip2Hsr = WeightChart(listOf(8.0, 7.0, 6.0, 6.0, 5.0, 5.0, 4.0, 3.0, 3.0, 2.0, 1.0, 1.0, 0.0))
    private val fox40Rebound = WeightChart(listOf(10.0, 9.0, 8.0, 8.0, 7.0, 7.0, 6.0, 5.0, 5.0, 4.0, 3.0, 3.0, 2.0))
    private val fox36Psi = WeightChart(listOf(66.0, 70.0, 74.0, 78.0, 82.0, 86.0, 89.0, 94.0, 99.0, 105.0, 109.0, 113.0, 117.0))
    private val fox38Psi = WeightChart(listOf(72.0, 76.0, 80.0, 84.0, 89.0, 93.0, 97.0, 102.0, 106.0, 110.0, 114.0, 119.0, 123.0))
    private val fox38Psi2027 = WeightChart(listOf(54.0, 58.0, 62.0, 67.0, 71.0, 75.0, 80.0, 84.0, 88.0, 93.0, 97.0, 100.0, 104.0))

    /** Fox 40: ranges for four weight bands, one air chamber. */
    private val fox40Ranges = PressureRanges(
        listOf(
            PressureRangeRow(54..68, 52..64),
            PressureRangeRow(68..82, 64..76),
            PressureRangeRow(82..95, 76..87),
            PressureRangeRow(95..113, 87..101),
        ),
    )

    /** Forks from Fox's manuals: starting values and tables, but no click totals (GRIP2: LSC only). */
    private fun foxManualFork(
        id: String, name: String, travelMm: Int, psi: WeightChart?, maxPsi: Double?, lsr: WeightChart, hsr: WeightChart,
        spacersStock: Int?, spacersMax: Int,
    ) = ForkModel(
        id = id, displayName = name, travelMm = travelMm,
        lscMax = if ("grip2" in id) 16 else null, hscMax = null, reboundMode = ReboundMode.SPLIT, reboundMax = null, hsrMax = null,
        pressureChart = psi, maxPressurePsi = maxPsi, lsrChart = lsr, hsrChart = hsr,
        spacersStock = spacersStock, spacersMax = spacersMax, chartSource = "Fox", lscStart = 10, hscStart = 5,
        pressureRanges = if (psi == null) fox40Ranges else null, hscUnpublished = true, hsrUnpublished = true,
    )

    private fun fox36Grip2(mm: Int, stock: Int, max: Int) =
        foxManualFork("fox36_grip2_$mm", "Fox 36 GRIP2", mm, fox36Psi, 120.0, grip2Lsr, grip2Hsr, stock, max)
    private fun fox38Grip2(mm: Int, stock: Int, max: Int) =
        foxManualFork("fox38_grip2_$mm", "Fox 38 GRIP2", mm, fox38Psi, 140.0, grip2Lsr, grip2Hsr, stock, max)
    private fun fox36X2(id: String, mm: Int, stock: Int?, max: Int) =
        foxManualFork("fox36_gripx2_$id", "Fox 36 Factory GRIP X2", mm, fox36Psi, 120.0, gripX2Lsr, gripX2Hsr, stock, max)
    private fun fox38X2(id: String, mm: Int, stock: Int, max: Int) =
        foxManualFork("fox38_gripx2_$id", "Fox 38 Factory GRIP X2", mm, fox38Psi, 140.0, gripX2Lsr, gripX2Hsr, stock, max)
    /** 2027: new, lower pressure table; max pressure disputed (issue #17). */
    private fun fox38X2in2027(mm: Int, stock: Int, max: Int) =
        foxManualFork("fox38_gripx2_${mm}_2027", "Fox 38 Factory GRIP X2", mm, fox38Psi2027, null, gripX2Lsr, gripX2Hsr, stock, max)
    private fun fox40(id: String, name: String, mm: Int, stock: Int, max: Int) =
        foxManualFork(id, name, mm, null, 120.0, fox40Rebound, fox40Rebound, stock, max)

    private val foxManualForks = listOf(
        fox36Grip2(130, 5, 9), fox36Grip2(140, 4, 8), fox36Grip2(150, 2, 7), fox36Grip2(160, 1, 6), fox36Grip2(170, 0, 5),
        fox38Grip2(150, 4, 6), fox38Grip2(160, 3, 6), fox38Grip2(170, 2, 5), fox38Grip2(180, 1, 4),
        fox40("fox40_grip2_190", "Fox 40 GRIP2", 190, 3, 7), fox40("fox40_grip2_203", "Fox 40 GRIP2", 203, 2, 5),
        fox36X2("130_2025", 130, 5, 9), fox36X2("150_2025", 150, 2, 7), fox36X2("170_2025", 170, 0, 5), fox36X2("140", 140, 4, 8),
        // 150/160 mm from 2026: Fox's documents swap the factory spacer counts (issue #9)
        fox36X2("150_2026", 150, null, 7), fox36X2("160_2026", 160, null, 6),
        fox38X2("150", 150, 4, 6), fox38X2("160", 160, 3, 6), fox38X2("170", 170, 2, 5), fox38X2("180_2026", 180, 1, 4),
        fox38X2in2027(160, 2, 6), fox38X2in2027(170, 1, 5), fox38X2in2027(180, 1, 4),
        fox40("fox40_gripx2_190", "Fox 40 Factory GRIP X2", 190, 3, 7), fox40("fox40_gripx2_203", "Fox 40 Factory GRIP X2", 203, 2, 5),
    )

    private val expectedForks = listOf(
        ForkModel(
            id = "fox38_gripx2", displayName = "Fox 38 Factory GRIP X2", travelMm = 180,
            lscMax = 18, hscMax = 8, reboundMode = ReboundMode.SPLIT, reboundMax = 16, hsrMax = 8,
            pressureChart = WeightChart(listOf(72.0, 76.0, 80.0, 84.0, 89.0, 93.0, 97.0, 102.0, 106.0, 110.0, 114.0, 119.0, 123.0)),
            maxPressurePsi = 140.0, lsrChart = gripX2Lsr, hsrChart = gripX2Hsr,
            spacersStock = 1, spacersMax = 4, chartSource = "Fox", lscStart = 10, hscStart = 5,
        ),
        ForkModel(
            id = "fox36_gripx2", displayName = "Fox 36 Factory GRIP X2", travelMm = 160,
            lscMax = 18, hscMax = 8, reboundMode = ReboundMode.SPLIT, reboundMax = 16, hsrMax = 8,
            pressureChart = WeightChart(listOf(66.0, 70.0, 74.0, 78.0, 82.0, 86.0, 89.0, 94.0, 99.0, 105.0, 109.0, 113.0, 117.0)),
            maxPressurePsi = 120.0, lsrChart = gripX2Lsr, hsrChart = gripX2Hsr,
            spacersStock = 1, spacersMax = 6, chartSource = "Fox", lscStart = 10, hscStart = 5,
        ),
    ) + foxManualForks + listOf("m2" to "m.2", "m3" to "m.3").flatMap { (id, name) ->
        listOf(160, 170, 180).map { ohlinsRxf38("ohlins_rxf38_${id}_$it", "Öhlins RXF38 $name Air $it", it) }
    }

    /** Owner's manuals m.2 and m.3, p. 9: rider weight, main chamber, ramp-up chamber. */
    private val rxf38Ranges get() = PressureRanges(
        listOf(
            PressureRangeRow(50..60, 70..80, 160..170),
            PressureRangeRow(60..70, 80..90, 170..180),
            PressureRangeRow(70..80, 90..100, 180..190),
            PressureRangeRow(80..90, 100..110, 190..200),
            PressureRangeRow(90..100, 110..120, 200..210),
            PressureRangeRow(100..110, 120..130, 210..220),
            PressureRangeRow(110..120, 130..140, 220..230),
        ),
    )

    /** Öhlins publishes click ranges but no max pressure and no chart in the app's weight rows. */
    private fun ohlinsRxf38(id: String, name: String, travelMm: Int) = ForkModel(
        id = id, displayName = name, travelMm = travelMm,
        lscMax = 16, hscMax = 3, reboundMode = ReboundMode.SINGLE, reboundMax = 16, hsrMax = null,
        pressureChart = null, maxPressurePsi = null, lsrChart = null, hsrChart = null,
        spacersStock = null, spacersMax = null, chartSource = "Öhlins", lscStart = null, hscStart = null,
        pressureRanges = rxf38Ranges,
    )

    private fun shock(id: String, name: String, lsc: Int?, hsc: Int?, mode: ReboundMode, reb: Int?, hsr: Int?, lever: Boolean, fox: Boolean) =
        ShockModel(
            id = id, displayName = name, strokeMm = 65.0, eyeToEyeMm = 205,
            lscMax = lsc, hscMax = hsc, reboundMode = mode, reboundMax = reb, hsrMax = hsr, hasClimbLever = lever,
            preloadHintResId = if (fox) R.string.hint_s_pre_fox else R.string.hint_s_pre_generic,
            preloadRangeResId = if (fox) R.string.range_preload_fox else R.string.range_preload_generic,
        )

    /** Fox DHX2 manual 2026, rows 200–725 lbs. */
    private val dhx2Chart2026 = SpringChart(
        listOf(14, 14, 13, 13, 12, 11, 11, 10, 10, 9, 8, 8, 7, 6, 6, 5, 4, 4, 4, 3, 2, 2).mapIndexed { i, lsr ->
            val lbs = 200.0 + 25 * i
            when {
                lbs <= 325 -> SpringChartRow(lbs, lsr, lsc = 11..12, hsc = 6..7)
                lbs <= 500 -> SpringChartRow(lbs, lsr, lsc = 9..10, hsc = 4..5)
                else -> SpringChartRow(lbs, lsr, lsc = 7..8, hsc = 2..3)
            }
        },
    )

    private fun airRow(psi: IntRange, lsr: IntRange, hsr: IntRange? = null, lsc: IntRange? = null, hsc: IntRange? = null) = AirDampingRow(psi, lsr, hsr, lsc, hsc)

    /** Fox FLOAT X2 manuals 2021–2025: single pressures, every column a range. */
    private val floatX2Chart2021 = AirDampingChart(
        listOf(
            airRow(90..90, 16..18, 7..8, 16..18, 7..8), airRow(100..100, 15..17, 7..8, 16..18, 7..8),
            airRow(110..110, 14..16, 6..7, 15..17, 7..8), airRow(120..120, 13..15, 6..7, 15..17, 7..8),
            airRow(130..130, 12..14, 5..6, 14..16, 6..7), airRow(140..140, 11..13, 5..6, 14..16, 6..7),
            airRow(150..150, 10..12, 5..6, 13..15, 6..7), airRow(160..160, 9..11, 4..5, 13..15, 6..7),
            airRow(170..170, 8..10, 4..5, 12..14, 5..6), airRow(180..180, 7..9, 4..5, 11..13, 5..6),
            airRow(190..190, 7..9, 3..4, 10..12, 5..6), airRow(200..200, 6..8, 3..4, 9..11, 4..5),
            airRow(210..210, 6..8, 3..4, 8..10, 4..5), airRow(220..220, 5..7, 2..3, 7..9, 4..5),
            airRow(230..230, 4..6, 2..3, 6..8, 4..5), airRow(240..240, 3..5, 2..3, 5..7, 3..4),
            airRow(250..250, 2..4, 2..3, 4..6, 3..4), airRow(260..260, 2..4, 1..2, 2..4, 3..4),
            airRow(270..270, 1..3, 1..2, 2..4, 3..4), airRow(280..280, 1..3, 1..2, 2..4, 2..3),
            airRow(290..290, 1..3, 0..1, 1..3, 2..3), airRow(300..300, 1..2, 0..1, 1..3, 2..3),
        ),
    )

    /** Fox FLOAT X2 manual 2026: pressure bands. */
    private val floatX2Chart2026 = AirDampingChart(
        listOf(
            airRow(0..100, 13..13, 7..7, 11..13, 6..7), airRow(100..120, 12..12, 7..7, 11..13, 6..7),
            airRow(120..140, 11..11, 6..6, 11..13, 6..7), airRow(140..160, 10..10, 6..6, 9..10, 4..5),
            airRow(160..180, 9..9, 5..5, 9..10, 4..5), airRow(180..200, 8..8, 4..4, 9..10, 4..5),
            airRow(200..220, 7..7, 4..4, 9..10, 4..5), airRow(220..240, 6..6, 3..3, 9..10, 4..5),
            airRow(240..260, 5..5, 2..2, 7..8, 2..3), airRow(260..280, 4..4, 2..2, 7..8, 2..3),
            airRow(280..300, 3..3, 1..1, 7..8, 2..3),
        ),
    )

    /** Fox FLOAT X manuals 2022–2027: rebound only. */
    private val floatXChart = AirDampingChart(
        listOf(
            airRow(0..100, 10..10), airRow(100..120, 10..10), airRow(120..140, 9..9), airRow(140..160, 8..8), airRow(160..180, 7..7),
            airRow(180..200, 6..6), airRow(200..220, 5..5), airRow(220..240, 4..4), airRow(240..260, 3..3), airRow(260..280, 2..2), airRow(280..300, 1..1),
        ),
    )

    private fun sizes(text: String) = text.split(" ").map { size -> size.split("x").let { it[0].toInt() to it[1].toDouble() } }
    private fun sizeId(eye: Int, stroke: Double) = "${eye}x" + stroke.toString().removeSuffix(".0").replace(".", "")

    private fun airShock(id: String, name: String, eye: Int, stroke: Double, mode: ReboundMode, clicks: List<Int?>, lever: Boolean, max: Double, chart: AirDampingChart) =
        shock(id, name, clicks[0], clicks[1], mode, clicks[2], clicks[3], lever, fox = false)
            .copy(eyeToEyeMm = eye, strokeMm = stroke, spring = SpringType.AIR, maxPressurePsi = max, startsAtRiderWeight = true, airDampingChart = chart)

    private val expectedAirShocks: List<ShockModel> =
        sizes("185x50 185x55 205x60 205x62.5 205x65 210x50 210x55 225x70 225x75 230x57.5 230x60 230x65 250x70 250x75").map { (eye, stroke) ->
            airShock("fox_floatx2_${sizeId(eye, stroke)}", "Fox Float X2 Factory", eye, stroke, ReboundMode.SPLIT, listOf(null, null, null, 8), true, 300.0, floatX2Chart2021)
                .copy(hscUnpublished = true, climbLeverOptional = true)
        } + sizes("185x55 205x60 205x65 210x50 210x52.5 210x55 225x75 230x60 230x62.5 230x65 250x75").map { (eye, stroke) ->
            val lever = eye != 225 && eye != 250
            airShock("fox_floatx2_${sizeId(eye, stroke)}_2026", "Fox Float X2 Factory", eye, stroke, ReboundMode.SPLIT, listOf(16, 8, 16, 8), lever, 350.0, floatX2Chart2026)
        } + sizes(
            "165x37.5 165x40 165x42.5 165x45 190x37.5 190x40 190x42.5 190x45 185x47.5 185x50 185x52.5 185x55 210x47.5 210x50 210x52.5 210x55 " +
                "205x57.5 205x60 205x62.5 205x65 230x57.5 230x60 230x62.5 230x65 225x67.5 225x70 225x72.5 225x75 250x67.5 250x70 250x72.5 250x75",
        ).map { (eye, stroke) ->
            airShock("fox_floatx_${sizeId(eye, stroke)}", "Fox Float X Factory / Performance Elite", eye, stroke, ReboundMode.SINGLE, listOf(null, null, null, null), true, 350.0, floatXChart)
        } + sizes("185x55 190x45 205x60 205x62.5 205x65 210x50 210x52.5 210x55 230x60 230x65").map { (eye, stroke) ->
            airShock("fox_floatx_factory_${sizeId(eye, stroke)}_2027", "Fox Float X Factory", eye, stroke, ReboundMode.SINGLE, listOf(11, null, 16, null), true, 350.0, floatXChart)
        } + sizes("190x45 205x65 210x50 210x55").map { (eye, stroke) ->
            airShock("fox_floatx_pe_${sizeId(eye, stroke)}_2027", "Fox Float X Performance Elite", eye, stroke, ReboundMode.SINGLE, listOf(11, null, 16, null), true, 350.0, floatXChart)
        }

    /** The same table with its HSR column (Factory Series only). */
    private val dhx2FactoryChart2026 = SpringChart(
        dhx2Chart2026.rows.zip(listOf(8, 8, 7, 7, 7, 6, 6, 5, 5, 5, 4, 4, 3, 3, 2, 2, 2, 1, 1, 1, 1, 0)) { row, hsr -> row.copy(hsr = hsr) },
    )

    private val expectedShocks = listOf(
        shock("fox_dhx2_hsc_lsr", "Fox DHX2 (HSC · LSC · Rebound)", 16, 8, ReboundMode.SPLIT, 16, null, lever = true, fox = true)
            .copy(dampingChart = dhx2Chart2026),
        shock("fox_dhx2_coil", "Fox DHX2 Factory", 16, 8, ReboundMode.SPLIT, 16, 8, lever = true, fox = true),
        shock("fox_dhx2_factory_2026", "Fox DHX2 Factory", null, null, ReboundMode.SPLIT, null, null, lever = true, fox = true)
            .copy(dampingChart = dhx2FactoryChart2026, hscUnpublished = true, hsrUnpublished = true),
        shock("fox_dhx2_pe", "Fox DHX2 Performance Elite", 16, null, ReboundMode.SPLIT, 16, null, lever = false, fox = true),
    ) + expectedAirShocks + listOf(
        shock("rockshox_superdeluxe_coil", "RockShox Super Deluxe Coil Ultimate", 5, 5, ReboundMode.SINGLE, 20, null, lever = true, fox = false),
        shock("rockshox_vivid_coil", "RockShox Vivid Coil Ultimate", 5, 5, ReboundMode.SINGLE, 20, null, lever = true, fox = false),
    )

    @Test
    fun `forks match the verified values`() {
        assertEquals(expectedForks, ComponentCatalog.forks.map { it.copy(modelYears = emptyList(), provenance = emptyMap()) })
    }

    @Test
    fun `shocks match the verified values`() {
        assertEquals(expectedShocks, ComponentCatalog.shocks.map { it.copy(maker = null, modelYears = emptyList(), provenance = emptyMap()) })
    }

    @Test
    fun `every catalog field names a source`() {
        // pressureChart / maxPressurePsi are optional (e.g. Öhlins publishes neither); when present they carry a source like every field
        val forkFields = listOf("travelMm", "lscMax", "hscMax", "reboundMode", "reboundMax", "hsrMax")
        val shockFields = listOf("strokeMm", "eyeToEyeMm", "lscMax", "hscMax", "reboundMode", "reboundMax", "hsrMax", "hasClimbLever", "preloadGuide")
        val missing = ComponentCatalog.forks.flatMap { f -> (forkFields - f.provenance.keys).map { "${f.id}.$it" } } +
            ComponentCatalog.shocks.flatMap { s -> (shockFields - s.provenance.keys).map { "${s.id}.$it" } }
        assertTrue(missing.isEmpty(), "Fields without source: $missing")
        val foxWithoutChart = ComponentCatalog.forks.filter { it.chartSource == "Fox" && it.pressureChart == null && it.pressureRanges == null }
        assertTrue(foxWithoutChart.isEmpty(), "Fox forks lost their chart: ${foxWithoutChart.map { it.id }}")
    }

    @Test
    fun `manufacturer charts come from a manufacturer document for the entry's model years`() {
        for (fork in ComponentCatalog.forks) {
            for (chart in listOf("pressureChart", "lsrChart", "hsrChart")) {
                val source = fork.provenance[chart]?.source ?: continue
                assertTrue(source.url != null, "${fork.id}.$chart: chart without a document")
                assertTrue(fork.modelYears.all { it in source.modelYears }, "${fork.id}.$chart: source ${source.id} does not cover ${fork.modelYears}")
            }
        }
        for (shock in ComponentCatalog.shocks.filter { it.isAir }) {
            for ((field, from) in shock.provenance) {
                assertTrue(from.source.url != null && shock.modelYears.all { it in from.source.modelYears }, "${shock.id}.$field: ${from.source.id} does not cover ${shock.modelYears}")
            }
        }
    }

    @Test
    fun `every model year of a Fox fork finds exactly one entry per travel`() {
        val clashes = ComponentCatalog.forks.filter { it.chartSource == "Fox" }
            .flatMap { f -> f.modelYears.map { year -> Triple(f.displayName, f.travelMm, year) } }
            .groupBy { it }.filter { it.value.size > 1 }.keys
        assertTrue(clashes.isEmpty(), "Two entries for the same fork: $clashes")
        val shockClashes = ComponentCatalog.shocks.filter { it.isAir }
            .flatMap { s -> s.modelYears.map { year -> listOf(s.displayName, s.eyeToEyeMm, s.strokeMm, year) } }
            .groupBy { it }.filter { it.value.size > 1 }.keys
        assertTrue(shockClashes.isEmpty(), "Two entries for the same shock: $shockClashes")
        fun years(prefix: String) = ComponentCatalog.forks.filter { it.id.startsWith(prefix) }.flatMap { it.modelYears }.toSortedSet().toList()
        for (size in listOf(36, 38, 40)) {
            assertEquals(listOf(2021, 2022, 2023, 2024), years("fox${size}_grip2"))
            assertEquals(listOf(2025, 2026, 2027), years("fox${size}_gripx2"))
        }
    }

    @Test
    fun `a click total without a value must say it is unpublished`() {
        fun json(lsc: String) = """
            {"schemaVersion":1,"sources":{"s":{"title":"t","url":"u","modelYears":[2025],"retrieved":"2026-01-01"}},
             "forks":[{"id":"x","name":"X","maker":"M","modelYears":[2025],
               "travelMm":{"value":150,"source":"s"},"lscMax":$lsc,"hscMax":{"value":null,"source":"s"},
               "reboundMode":{"value":"single","source":"s"},"reboundMax":{"value":10,"source":"s"},"hsrMax":{"value":null,"unpublished":true,"source":"s"}
             }],"shocks":[]}
        """.trimIndent()
        assertThrows<IllegalArgumentException> { CatalogJson.parse(json("""{"value":null,"source":"s"}""")) }
        assertThrows<IllegalArgumentException> { CatalogJson.parse(json("""{"value":9,"unpublished":true,"source":"s"}""")) }
        val fork = CatalogJson.parse(json("""{"value":null,"unpublished":true,"source":"s"}""")).forks.single()
        assertEquals(listOf(null, false, true), listOf(fork.lscMax, fork.hasHsc, fork.hasHsr))
    }

    @Test
    fun `the Fox 38 pressure chart cites the 2025 manual`() {
        val provenance = ComponentCatalog.forkById("fox38_gripx2")!!.provenance.getValue("pressureChart")
        assertEquals("fox-fork-3638-2025", provenance.source.id)
        assertEquals(listOf(2025), provenance.source.modelYears)
        assertEquals("2026-09-29", provenance.source.retrieved)
    }

    @Test
    fun `unknown source ids are rejected`() {
        val json = """
            {"schemaVersion":1,"sources":{},"forks":[{"id":"x","name":"X","maker":"M","modelYears":[],
             "travelMm":{"value":150,"source":"nope"}}],"shocks":[]}
        """.trimIndent()
        assertThrows<IllegalStateException> { CatalogJson.parse(json) }
    }

    @Test
    fun `charts with the wrong row count are rejected`() {
        val json = """
            {"schemaVersion":1,"sources":{"s":{"title":"t","url":"u","modelYears":[2025],"retrieved":"2026-01-01"}},
             "forks":[{"id":"x","name":"X","maker":"M","modelYears":[2025],
               "travelMm":{"value":150,"source":"s"},"lscMax":{"value":10,"source":"s"},"hscMax":{"value":null,"source":"s"},
               "reboundMode":{"value":"single","source":"s"},"reboundMax":{"value":10,"source":"s"},"hsrMax":{"value":null,"source":"s"},
               "pressureChart":{"value":[1,2,3],"source":"s"}}],"shocks":[]}
        """.trimIndent()
        assertThrows<IllegalArgumentException> { CatalogJson.parse(json) }
    }

    @Test
    fun `the Level RR 2026 is in the bike catalog on its stock parts`() {
        val bike = ComponentCatalog.bikeById("mondraker_level_rr_2026")
        assertNotNull(bike)
        bike!!
        assertEquals("Mondraker Level RR 2026", bike.displayName)
        assertEquals(BikeProfiles.levelRr.id, bike.profileId)
        assertEquals(BikeProfiles.levelRr.stockForkId, bike.stockFork.catalogId)
        assertEquals(BikeProfiles.levelRr.stockShockId, bike.stockShock.catalogId)
        assertEquals(mapOf("L" to 500.0, "XL" to 500.0), bike.springLbsBySize)
    }

    @Test
    fun `bikes from the 2026-09 research sample keep their verified stock parts`() {
        fun part(id: String, fork: Boolean) = ComponentCatalog.bikeById(id)!!.let { if (fork) it.stockFork else it.stockShock }
        assertEquals(StockPart(null, "Fox 36 Performance Elite", travelMm = 150), part("canyon_spectral_cf_8_2027", fork = true))
        assertEquals(StockPart("fox_floatx_pe_210x55_2027", "Fox Float X Performance Elite", eyeToEyeMm = 210, strokeMm = 55.0, spring = SpringType.AIR), part("canyon_spectral_cf_8_2027", fork = false))
        assertEquals(StockPart(null, "RockShox ZEB Select+", travelMm = 180), part("canyon_torque_al_8_2027", fork = true))
        assertEquals(StockPart(null, "RockShox Vivid Select+", eyeToEyeMm = 250, strokeMm = 70.0, spring = SpringType.AIR), part("canyon_torque_al_8_2027", fork = false))
        assertEquals(StockPart(null, "Fox 38 Float Performance Grip", travelMm = 170), part("santacruz_megatower_90_2026", fork = true))
        assertEquals(StockPart(null, "Fox Float X Performance", eyeToEyeMm = 230, strokeMm = 65.0, spring = SpringType.AIR), part("santacruz_megatower_90_2026", fork = false))
        assertEquals(StockPart(null, "RockShox ZEB Select+", travelMm = 170), part("trek_slash_98_xt_di2_gen6", fork = true))
        assertEquals(StockPart(null, "RockShox Vivid Select+", eyeToEyeMm = 230, strokeMm = 65.0, spring = SpringType.AIR), part("trek_slash_98_xt_di2_gen6", fork = false))
        assertEquals(StockPart("fox36_gripx2_150_2026", "Fox 36 Float Factory GRIP X2", travelMm = 150), part("cube_stereo_c62_slt_2027", fork = true))
        assertEquals(StockPart("fox_floatx_factory_210x55_2027", "Fox Float X Factory", eyeToEyeMm = 210, strokeMm = 55.0, spring = SpringType.AIR), part("cube_stereo_c62_slt_2027", fork = false))
        assertEquals(StockPart("ohlins_rxf38_m2_170", "Öhlins RXF38 m.2", travelMm = 170), part("yt_capra_mx_core3_cf", fork = true))
        assertEquals(StockPart(null, "Öhlins TTX22 m.2", eyeToEyeMm = 230, strokeMm = 65.0), part("yt_capra_mx_core3_cf", fork = false))

        val capra = ComponentCatalog.bikeById("yt_capra_mx_core3_cf")!!
        assertEquals(mapOf("S" to 343.0, "M" to 365.0, "L" to 388.0, "XL" to 411.0, "XXL" to 434.0), capra.springLbsBySize)
        assertEquals("YT Industries Capra MX Core 3 CF", capra.displayName)
        assertEquals("Trek Slash 9.8 XT Di2 Gen 6", ComponentCatalog.bikeById("trek_slash_98_xt_di2_gen6")!!.displayName)
        assertEquals(listOf("Canyon", "Commencal", "Cube", "Husqvarna", "Mondraker", "Radon", "Santa Cruz", "Trek", "YT Industries"), ComponentCatalog.bikeMakers)
    }

    @Test
    fun `bikes from the 2027-01 research keep their verified stock parts`() {
        fun assertBike(id: String, fork: StockPart, shock: StockPart) {
            val bike = ComponentCatalog.bikeById(id)!!
            assertEquals(fork, bike.stockFork, id)
            assertEquals(shock, bike.stockShock, id)
        }
        assertBike("mondraker_foxy_carbon_rr_2026", StockPart(null, "Öhlins RXF36 m.3", travelMm = 160), StockPart(null, "Öhlins TTX Air", eyeToEyeMm = 205, strokeMm = 65.0, spring = SpringType.AIR))
        assertBike("mondraker_foxy_carbon_r_2026", StockPart(null, "Fox 36 Performance GRIP", travelMm = 160), StockPart(null, "Fox Float X Performance", eyeToEyeMm = 205, strokeMm = 65.0, spring = SpringType.AIR))
        assertBike("mondraker_summum_r_2027", StockPart(null, "RockShox BoXXer Select", travelMm = 200), StockPart(null, "RockShox Vivid Coil Select+", eyeToEyeMm = 225, strokeMm = 75.0, spring = SpringType.COIL))
        assertBike("commencal_supreme_dh_v5_2_signature_2027", StockPart(null, "Fox 40 Factory GRIP X2", travelMm = 200), StockPart(null, "Fox Float X2 Factory", eyeToEyeMm = 250, strokeMm = 75.0, spring = SpringType.AIR))
        assertBike("commencal_supreme_dh_v5_2_rockshox_2027", StockPart(null, "RockShox BoXXer Ultimate", travelMm = 200), StockPart(null, "RockShox Vivid Ultimate DH", eyeToEyeMm = 250, strokeMm = 75.0, spring = SpringType.COIL))
        assertBike("commencal_supreme_dh_v5_2_team_replica_2027", StockPart(null, "RockShox BoXXer Ultimate", travelMm = 200), StockPart(null, "RockShox Vivid Air Ultimate DH", eyeToEyeMm = 250, strokeMm = 75.0, spring = SpringType.AIR))
        assertBike("commencal_clash_v3_signature_2027", StockPart("fox38_gripx2_180_2027", "Fox 38 Factory GRIP X2", travelMm = 180), StockPart(null, "Fox Float X2 Factory", eyeToEyeMm = 230, strokeMm = 65.0, spring = SpringType.AIR))
        assertBike("commencal_clash_v3_rockshox_2027", StockPart(null, "RockShox ZEB Ultimate", travelMm = 180), StockPart(null, "RockShox Super Deluxe Select", eyeToEyeMm = 230, strokeMm = 65.0, spring = SpringType.AIR))
        assertBike("commencal_clash_v3_park_2027", StockPart(null, "Fox 38 Performance GRIP", travelMm = 180), StockPart(null, "Fox Float X Performance", eyeToEyeMm = 230, strokeMm = 65.0, spring = SpringType.AIR))
        assertBike("commencal_meta_sx_v5_signature_2027", StockPart("fox38_gripx2_170_2027", "Fox 38 Factory GRIP X2", travelMm = 170), StockPart(null, "Fox Float X2 Factory", eyeToEyeMm = 230, strokeMm = 65.0, spring = SpringType.AIR))
        assertBike("commencal_meta_sx_v5_essential_2027", StockPart(null, "Fox 38 Performance GRIP", travelMm = 170), StockPart(null, "Fox Float X Performance", eyeToEyeMm = 230, strokeMm = 65.0, spring = SpringType.AIR))
        assertBike("commencal_tempo_v2_rockshox_2027", StockPart(null, "RockShox Lyrik Ultimate", travelMm = 140), StockPart(null, "RockShox Super Deluxe Select", eyeToEyeMm = 210, strokeMm = 50.0, spring = SpringType.AIR))
        assertBike("radon_jab_mx_90_2024", StockPart(null, "RockShox Lyrik Ultimate", travelMm = 160), StockPart(null, "Fox Float X2 Performance", eyeToEyeMm = 205, strokeMm = 60.0, spring = SpringType.AIR))
        assertBike("radon_jab_mx_100_2024", StockPart("fox36_grip2_160", "Fox 36 Performance Elite GRIP2", travelMm = 160), StockPart(null, "Fox Float X2 Performance Elite", eyeToEyeMm = 205, strokeMm = 60.0, spring = SpringType.AIR))
        assertBike("radon_jab_mx_100_hd_2024", StockPart("fox38_grip2_170", "Fox 38 Factory GRIP2", travelMm = 170), StockPart("fox_floatx2_205x60", "Fox Float X2 Factory", eyeToEyeMm = 205, strokeMm = 60.0, spring = SpringType.AIR))
        assertBike("radon_jab_90_2025", StockPart(null, "RockShox Lyrik Select+", travelMm = 160), StockPart(null, "RockShox Vivid Select+", eyeToEyeMm = 205, strokeMm = 60.0, spring = SpringType.AIR))
        assertBike("radon_jab_100_2025", StockPart("fox38_gripx2_160", "Fox 38 Factory GRIP X2", travelMm = 160), StockPart("fox_floatx2_205x60", "Fox Float X2 Factory", eyeToEyeMm = 205, strokeMm = 60.0, spring = SpringType.AIR))

        assertEquals(mapOf("S" to 400.0, "M" to 450.0, "L" to 500.0, "XL" to 550.0), ComponentCatalog.bikeById("commencal_supreme_dh_v5_2_rockshox_2027")!!.springLbsBySize)
        assertEquals(mapOf("M" to 450.0, "L" to 500.0, "XL" to 550.0), ComponentCatalog.bikeById("mondraker_summum_r_2027")!!.springLbsBySize)
        assertEquals("Radon JAB MX 10.0 HD 2024", ComponentCatalog.bikeById("radon_jab_mx_100_hd_2024")!!.displayName)
    }

    @Test
    fun `the Husqvarna Mountain Cross MC2 2023 has its stock parts, air shock and motor`() {
        val mc2 = ComponentCatalog.bikeById("husqvarna_mountain_cross_mc2_2023")!!
        assertEquals("Husqvarna Mountain Cross MC2 2023", mc2.displayName)
        assertEquals(StockPart(null, "RockShox 35 Gold RL", travelMm = 150), mc2.stockFork)
        assertEquals(StockPart(null, "RockShox Deluxe Select+", eyeToEyeMm = 230, strokeMm = 62.5, spring = SpringType.AIR), mc2.stockShock)
        assertEquals("Shimano EP6, DU-EP600", mc2.motor)
        assertEquals("husqvarna-mc2-2023", mc2.provenance.getValue("motor").source.id)
        assertEquals(listOf(2023), mc2.provenance.getValue("stockShock").source.modelYears)
        assertTrue(mc2.springLbsBySize.isEmpty(), "air shock: no spring per size")
    }

    @Test
    fun `every bike field names a source`() {
        val missing = ComponentCatalog.bikes.flatMap { b -> (listOf("stockFork", "stockShock") - b.provenance.keys).map { "${b.id}.$it" } }
        assertTrue(missing.isEmpty(), "Fields without source: $missing")
    }

    @Test
    fun `a bike pointing at an unknown fork is rejected`() {
        val json = """
            {"schemaVersion":1,"sources":{"s":{"title":"t","url":"u","modelYears":[2026],"retrieved":"2026-01-01"}},
             "forks":[],"shocks":[],
             "bikes":[{"id":"b","maker":"M","model":"X","modelYears":[2026],
               "stockFork":{"value":{"catalogId":"nope","name":"F"},"source":"s"},
               "stockShock":{"value":{"catalogId":null,"name":"S"},"source":"s"}}]}
        """.trimIndent()
        assertThrows<IllegalArgumentException> { CatalogJson.parse(json) }
    }

    @Test
    fun `a catalog without bikes still parses`() {
        val json = """{"schemaVersion":1,"sources":{},"forks":[],"shocks":[]}"""
        assertTrue(CatalogJson.parse(json).bikes.isEmpty())
    }
}
