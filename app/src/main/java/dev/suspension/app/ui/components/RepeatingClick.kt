package dev.suspension.app.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOLD_DELAY_MS = 450L
private const val REPEAT_MS = 90L

/**
 * A click that repeats while the button is held, for going from 60 to 98 kg without 38 taps. A plain
 * tap, and a click by a screen reader, is still exactly one [onClick].
 */
fun Modifier.repeatingClickable(enabled: Boolean = true, onClickLabel: String, onClick: () -> Unit): Modifier = composed {
    val interactions = remember { MutableInteractionSource() }
    val action by rememberUpdatedState(onClick)
    // True once a hold has repeated: letting go must not add one more step.
    val repeated = remember { mutableStateOf(false) }
    LaunchedEffect(interactions) {
        var hold: Job? = null
        interactions.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    repeated.value = false
                    hold?.cancel()
                    hold = launch {
                        delay(HOLD_DELAY_MS)
                        while (true) {
                            repeated.value = true
                            action()
                            delay(REPEAT_MS)
                        }
                    }
                }
                is PressInteraction.Release -> hold?.cancel()
                is PressInteraction.Cancel -> {
                    hold?.cancel()
                    repeated.value = false
                }
            }
        }
    }
    clickable(interactionSource = interactions, indication = LocalIndication.current, enabled = enabled, onClickLabel = onClickLabel) {
        if (repeated.value) repeated.value = false else action()
    }
}
