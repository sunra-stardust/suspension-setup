package dev.suspension.app.data

import org.json.JSONObject

/**
 * What "reset" puts into the Vorlagen: Basis shows the plain starting values (manufacturer figures
 * where they exist), every other built-in Vorlage its riding profile as edits relative to them — so
 * the rider still sees how far Downhill or Tour is from the recommendation.
 */
object PresetDefaults {
    private val FORK_REBOUND = setOf("f_lsr", "f_hsr")

    /** Row id → profile edit of [scenario]; rows that stay on the starting value are absent. */
    fun editsFor(scenario: Scenario, bike: Bike, weightKg: Double): Map<String, Edit> {
        val profile = BikeParts.profile(bike)
        val fork = BikeParts.fork(bike, profile)
        // Offsets are taken at the baseline temperature; the starting values carry the temperature shift.
        val rows = listOfNotNull(
            ScenarioData.buildForkGroup(fork, weightKg, REFERENCE_TEMP_C),
            ScenarioData.buildShockGroup(BikeParts.shock(bike, profile), weightKg, REFERENCE_TEMP_C, profile),
            ScenarioData.buildTiresGroup(profile, REFERENCE_TEMP_C),
            ScenarioData.buildFrameGroup(profile),
        ).flatMap { it.rows }
        return rows.mapNotNull { row ->
            // With a pressure chart the rebound already follows the Vorlage's pressure; an offset would count twice.
            if (row.id in FORK_REBOUND && fork.pressureChart != null && fork.lsrChart != null) return@mapNotNull null
            // No offset around a pressure nobody knows yet.
            if (row is RowSpec.Stepper && !row.startKnown) return@mapNotNull null
            val edit = when (row) {
                is RowSpec.Stepper -> RowValues.editFor(row, row.defaults[scenario.index])
                is RowSpec.Toggle -> RowValues.editFor(row, row.defaults[scenario.index])
            }
            edit?.let { row.id to it }
        }.toMap()
    }

    /** Drops all edits of the bike, then writes the profiles. The rider's own Vorlagen have none and show the starting values. */
    fun reset(doc: JSONObject, bikeId: String) {
        GarageDoc.clearEdits(doc, bikeId)
        val garage = GarageJson.parse(doc)
        val bike = garage.bikes.first { it.id == bikeId }
        for (vorlage in garage.vorlagen) {
            val scenario = vorlage.builtIn ?: continue
            editsFor(scenario, bike, garage.weightKg).forEach { (rowId, edit) -> GarageDoc.setEdit(doc, bikeId, vorlage.id, rowId, edit) }
        }
    }
}
