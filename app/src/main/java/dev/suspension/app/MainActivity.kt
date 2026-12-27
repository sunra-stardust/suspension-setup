package dev.suspension.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.suspension.app.care.CareReminders
import dev.suspension.app.care.CareRepository
import dev.suspension.app.data.LanguageStore
import dev.suspension.app.safety.CrashGuard
import dev.suspension.app.safety.CrashLoopPolicy
import dev.suspension.app.ui.AppRoot
import dev.suspension.app.ui.SafeModeScreen
import dev.suspension.app.ui.theme.AppTheme
import dev.suspension.app.ui.theme.SuspensionSetupTheme
import dev.suspension.app.update.Distribution
import dev.suspension.app.update.UpdateViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    /** Bumped each time a reminder notification asks to open Pflege → Kalender. */
    private val careRequest = mutableIntStateOf(0)

    private fun handleCareIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(CareReminders.EXTRA_OPEN_CARE, false) == true) careRequest.intValue++
        // Debug builds only: run the daily reminder check once, now (acceptance test of the worker).
        if (BuildConfig.DEBUG && intent?.getBooleanExtra(CareReminders.EXTRA_RUN_CHECK, false) == true) CareReminders.runOnce(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleCareIntent(intent)
    }
    // The in-app language choice overrides the device language for everything this activity shows.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageStore.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val crashGuard = CrashGuard.from(this)
        if (savedInstanceState == null) handleCareIntent(intent)
        val updater = Distribution.updater(applicationContext)
        val storeUrl = Distribution.storeUrl(applicationContext)
        val updatePrefs = getSharedPreferences("updates", MODE_PRIVATE)
        setContent {
            SuspensionSetupTheme {
                Surface(color = AppTheme.colors.bg, modifier = Modifier.fillMaxSize()) {
                    val updates = updater?.let { viewModel { UpdateViewModel(it, updatePrefs) } }
                    var safeMode by rememberSaveable { mutableStateOf(crashGuard.shouldEnterSafeMode()) }
                    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                        if (safeMode) {
                            SafeModeScreen(updates = updates, storeUrl = storeUrl, onContinue = {
                                crashGuard.clear()
                                safeMode = false
                            })
                        } else {
                            LaunchedEffect(Unit) {
                                delay(CrashLoopPolicy.HEALTHY_AFTER_MS)
                                crashGuard.clear()
                            }
                            LaunchedEffect(updates) { updates?.autoCheck() }
                            // The daily check lives in WorkManager; re-register it in case the app was updated or
                            // data restored. Not before safe mode is ruled out: it reads the rider's files.
                            LaunchedEffect(Unit) {
                                if (CareRepository.get(this@MainActivity).state.value.remindersEnabled) CareReminders.schedule(applicationContext)
                            }
                            AppRoot(updates, careRequest = careRequest.intValue, onLanguageChange = { language ->
                                LanguageStore.set(this@MainActivity, language)
                                recreate()
                            })
                        }
                    }
                }
            }
        }
    }
}
