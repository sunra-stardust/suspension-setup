package dev.suspension.app.data

/**
 * Everything the screens derive from the garage for the selected bike and Vorlage: parts, traits and
 * the Setup rows. Pure, so Setup, Diagnose and Basics can't disagree about what is on the bike.
 */
class BikeState private constructor(
    val garage: Garage,
    val bike: Bike,
    val vorlage: Vorlage,
    val profile: BikeProfile,
    val fork: ForkModel,
    val shock: ShockModel,
    val traits: BikeTraits,
    val groups: List<Group>,
) {
    /** The rider's edits in the selected Vorlage. */
    val edits: Map<String, Edit> get() = bike.editsFor(vorlage.id)
    /** What the app's riding profile changes in the selected Vorlage; null for the rider's own Vorlagen. */
    val profileEdits: Map<String, Edit>? by lazy { vorlage.builtIn?.let { PresetDefaults.editsFor(it, bike, garage.weightKg) } }
    val rows: List<RowSpec> get() = groups.flatMap { it.rows }

    /** False while a fork without a chart still runs on the former default instead of its sticker's pressure. */
    val forkPsiEntered: Boolean get() = ForkPressure.legacyBaseline(bike) == null

    /** What the own-fork form starts with; it shows a pressure only when the rider has entered one. */
    val customFork: ForkModel get() = BikeParts.customFork(bike, profile).let {
        val psi = if (bike.forkId == CUSTOM_ID) ForkPressure.startingPsi(bike) else it.baselinePsi.takeUnless { _ -> it.needsCheck }
        it.copy(baselinePsi = psi)
    }
    val customShock: ShockModel get() = BikeParts.customShock(bike, profile)

    companion object {
        /** [forkName]/[shockName]: localized names for own parts the rider left unnamed. */
        fun of(garage: Garage, forkName: String = "", shockName: String = "", vorlageId: String = garage.selectedVorlage.id): BikeState {
            val bike = garage.selectedBike
            val vorlage = garage.vorlagen.firstOrNull { it.id == vorlageId } ?: garage.selectedVorlage
            val profile = BikeParts.profile(bike)
            val fork = BikeParts.fork(bike, profile).let { if (it.isCustom) it.copy(displayName = it.displayName.ifBlank { forkName }) else it }
            val shock = BikeParts.shock(bike, profile).let { if (it.isCustom) it.copy(displayName = it.displayName.ifBlank { shockName }) else it }
            val traits = BikeTraits.of(profile, fork, shock, bike.catalogBikeId?.let(ComponentCatalog::bikeById))
            val edits = bike.editsFor(vorlage.id)
            val groups = listOfNotNull(
                ScenarioData.buildForkGroup(fork, garage.weightKg, garage.tempC, edits),
                ScenarioData.buildShockGroup(shock, garage.weightKg, garage.tempC, profile, ebike = traits.has(Trait.EBIKE), edits = edits),
                ScenarioData.buildTiresGroup(profile, garage.tempC),
                ScenarioData.buildFrameGroup(profile),
            )
            return BikeState(garage, bike, vorlage, profile, fork, shock, traits, groups)
        }
    }
}
