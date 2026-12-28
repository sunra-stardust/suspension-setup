package dev.suspension.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.suspension.app.R
import dev.suspension.app.care.CareRepository
import dev.suspension.app.data.AppLanguage
import dev.suspension.app.data.BackupStore
import dev.suspension.app.data.BikeState
import dev.suspension.app.data.BikeTraits
import dev.suspension.app.data.Garage
import dev.suspension.app.data.GarageRepository
import dev.suspension.app.data.LanguageStore
import dev.suspension.app.data.RideLogRepository
import dev.suspension.app.ui.care.CareActions
import dev.suspension.app.ui.care.CareScreen
import dev.suspension.app.ui.care.ServiceEntryScreen
import dev.suspension.app.ui.components.AppTab
import dev.suspension.app.ui.components.BottomNavBar
import dev.suspension.app.ui.theme.AppTheme
import dev.suspension.app.update.UpdateViewModel
import kotlinx.coroutines.delay
import java.time.LocalDate

private enum class Overlay { NONE, FORK, SHOCK, BIKES, RIDE_LOG, DIAGNOSE }

/**
 * The app below the safe-mode decision: notices, the selected tab, its overlays, the bottom bar.
 * Each tab has its own ViewModel; all of them read the same repositories.
 */
@Composable
fun AppRoot(updates: UpdateViewModel?, careRequest: Int, onLanguageChange: (AppLanguage) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val messages = viewModel { MessagesViewModel() }
    val setup = viewModel { SetupViewModel(GarageRepository.get(app), RideLogRepository.get(app), messages) }
    val diagnose = viewModel { DiagnoseViewModel(GarageRepository.get(app)) }
    val basics = viewModel { BasicsViewModel(GarageRepository.get(app), RideLogRepository.get(app), BackupStore(app), messages) }
    val rideLog = viewModel { RideLogViewModel(GarageRepository.get(app), RideLogRepository.get(app), messages) }
    val care = viewModel { CareViewModel(CareRepository.get(app), GarageRepository.get(app), messages, createSavedStateHandle(), app) }

    var selectedTab by rememberSaveable { mutableIntStateOf(AppTab.SETUP.ordinal) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    LaunchedEffect(careRequest) {
        if (careRequest > 0) {
            selectedTab = AppTab.CARE.ordinal
            care.openCalendar()
            overlay = Overlay.NONE
        }
    }

    // Saved by an earlier release it can point past today's tabs.
    val tab = AppTab.entries.getOrElse(selectedTab) { AppTab.SETUP }

    val garage by setup.state.collectAsState()
    val state = rememberBikeState(garage)

    Column(modifier = Modifier.fillMaxSize()) {
        if (updates != null) UpdateBanner(updates)
        StorageNotices()
        Box(modifier = Modifier.weight(1f)) {
            when (tab) {
                AppTab.SETUP -> SetupTab(setup, state, onOpen = { overlay = it })
                AppTab.BASICS -> BasicsScreen(
                    listState = rememberTabListState(),
                    bike = state.profile,
                    fork = state.fork,
                    shock = state.shock,
                    updates = updates,
                    traits = state.traits,
                    language = remember { LanguageStore.get(context) },
                    onLanguageChange = onLanguageChange,
                    onReset = { basics.reset(); selectedTab = AppTab.SETUP.ordinal },
                    backup = { BackupSection(basics) },
                )
                AppTab.CARE -> CareTab(care, state.traits)
            }
            CareEntryOverlay(care, state.traits)
            SetupOverlay(overlay, setup, state, onClose = { overlay = Overlay.NONE })
            if (overlay == Overlay.RIDE_LOG) RideLogOverlay(rideLog, state, onDismiss = { overlay = Overlay.NONE })
            if (overlay == Overlay.DIAGNOSE) DiagnoseOverlay(state, rememberOtherVorlagen(state), setup::selectVorlage, diagnose::apply, onDismiss = { overlay = Overlay.NONE })
            MessageLine(messages, modifier = Modifier.align(Alignment.BottomCenter))
        }
        BottomNavBar(selected = tab, onSelect = {
            selectedTab = it.ordinal
            // Nothing typed to lose here, and the tab would stay hidden behind it.
            if (overlay == Overlay.DIAGNOSE) overlay = Overlay.NONE
        })
    }
}

/** Own parts without a name get a localized default instead of a blank heading. */
@Composable
internal fun rememberBikeState(garage: Garage, vorlageId: String = garage.selectedVorlage.id): BikeState {
    val forkName = stringResource(R.string.custom_fork_default_name)
    val shockName = stringResource(R.string.custom_shock_default_name)
    return remember(garage, vorlageId, forkName, shockName) { BikeState.of(garage, forkName, shockName, vorlageId) }
}

/** The selected bike in every Vorlage but the selected one. */
@Composable
private fun rememberOtherVorlagen(state: BikeState): List<BikeState> =
    state.garage.vorlagen.filter { it.id != state.vorlage.id }.map { key(it.id) { rememberBikeState(state.garage, it.id) } }

@Composable
private fun rememberTabListState(): LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

@Composable
private fun StorageNotices() {
    val context = LocalContext.current
    val garage = remember { GarageRepository.get(context) }
    val care = remember { CareRepository.get(context) }
    val rides = remember { RideLogRepository.get(context) }
    val garageProblem by garage.problem.collectAsState()
    val careProblem by care.problem.collectAsState()
    val ridesProblem by rides.problem.collectAsState()
    StorageNotice(
        problem = garageProblem ?: careProblem ?: ridesProblem,
        onRetry = { garage.retrySave(); care.retrySave(); rides.retrySave() },
        onDismiss = { garage.dismissProblem(); care.dismissProblem(); rides.dismissProblem() },
    )
}

@Composable
private fun SetupTab(model: SetupViewModel, state: BikeState, onOpen: (Overlay) -> Unit) {
    SetupScreen(
        state = state,
        otherStates = rememberOtherVorlagen(state),
        listState = rememberTabListState(),
        bikeName = state.bike.displayName(),
        onVorlageSelected = model::selectVorlage,
        onEdit = model::setEdit,
        onForkPsi = model::setForkPsi,
        onWeightChange = model::setWeight,
        onTempChange = model::setTemp,
        onOpenForkPicker = { onOpen(Overlay.FORK) },
        onOpenShockPicker = { onOpen(Overlay.SHOCK) },
        onOpenBikes = { onOpen(Overlay.BIKES) },
        onOpenRideLog = { onOpen(Overlay.RIDE_LOG) },
        onOpenDiagnose = { onOpen(Overlay.DIAGNOSE) },
        onAddVorlage = model::addVorlage,
        onRenameVorlage = model::renameVorlage,
        onDeleteVorlage = model::deleteVorlage,
    )
}

@Composable
private fun SetupOverlay(overlay: Overlay, model: SetupViewModel, state: BikeState, onClose: () -> Unit) {
    when (overlay) {
        Overlay.FORK -> ForkPickerOverlay(
            currentForkId = state.bike.forkId,
            initialCustomFork = state.customFork,
            onSelectCatalog = model::selectFork,
            onSaveCustom = model::saveOwnFork,
            onDismiss = onClose,
        )
        Overlay.SHOCK -> ShockPickerOverlay(
            currentShockId = state.bike.shockId,
            initialCustomShock = state.customShock,
            onSelectCatalog = model::selectShock,
            onSaveCustom = model::saveOwnShock,
            onDismiss = onClose,
        )
        Overlay.BIKES -> BikesOverlay(
            garage = state.garage,
            onSelect = model::selectBike,
            onAddCatalog = model::addCatalogBike,
            onAdd = model::addBike,
            onCopy = model::copyBike,
            onRename = model::renameBike,
            onDelete = model::deleteBike,
            onDismiss = onClose,
        )
        Overlay.RIDE_LOG, Overlay.DIAGNOSE, Overlay.NONE -> Unit
    }
}

@Composable
private fun CareTab(model: CareViewModel, traits: BikeTraits) {
    val store by model.state.collectAsState()
    val section by model.section.collectAsState()
    val today = LocalDate.now()
    CareScreen(
        sectionId = section,
        onSectionChange = model::openSection,
        data = model.data(store),
        today = today,
        bike = traits,
        actions = CareActions(
            onPurchaseDate = model::setPurchaseDate,
            onOdometer = { km -> model.setOdometer(km, today) },
            onReminders = model::setReminders,
            onKmPerHour = model::setKmPerHour,
            onTaskReminder = model::setTaskReminder,
            onLogService = model::logService,
            onEditEntry = model::editEntry,
        ),
    )
}

@Composable
private fun CareEntryOverlay(model: CareViewModel, traits: BikeTraits) {
    val key = model.entry.collectAsState().value ?: return
    val store by model.state.collectAsState()
    val data = model.data(store)
    val today = LocalDate.now()
    val editing = if (key.startsWith("edit:")) data.log.firstOrNull { it.id == key.removePrefix("edit:") } else null
    if (key.startsWith("edit:") && editing == null) {
        LaunchedEffect(key) { model.closeEntry() } // the entry is gone
        return
    }
    ServiceEntryScreen(
        initial = editing,
        preselected = if (key.startsWith("new:")) key.removePrefix("new:").split(",") else emptyList(),
        odometerKm = data.odometerKm,
        today = today,
        bike = traits,
        onSave = { model.saveEntry(it, today) },
        onDelete = editing?.let { e -> { model.deleteEntry(e.id) } },
        onCancel = model::closeEntry,
    )
}

/** Disappears by itself; one with "undo" stays longer. */
@Composable
private fun MessageLine(messages: MessagesViewModel, modifier: Modifier) {
    val message = messages.message.collectAsState().value ?: return
    LaunchedEffect(message) {
        delay(if (message.undo != null) 10_000 else 4_000)
        messages.dismiss()
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(16.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AppTheme.colors.ink)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = stringResource(message.textResId, *message.args.toTypedArray()),
            style = AppTheme.type.body,
            color = AppTheme.colors.bg,
            modifier = Modifier.weight(1f, fill = false),
        )
        message.undo?.let { undo ->
            Text(
                text = stringResource(R.string.action_undo),
                style = AppTheme.type.rowLabel,
                color = AppTheme.colors.bg,
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clickable { undo(); messages.dismiss() }
                    .wrapContentHeight(Alignment.CenterVertically),
            )
        }
    }
}
