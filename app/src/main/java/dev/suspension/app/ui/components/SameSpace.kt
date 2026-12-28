package dev.suspension.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * Shows [current] in the space the largest of [current] and [others] needs. The rider switches between
 * Vorlagen to compare values, so nothing may move when a line is longer, shorter or missing in one of them.
 * The others are only measured: not placed, so neither visible, tappable nor read out.
 */
@Composable
fun <T> SameSpace(
    current: T,
    others: List<T>,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable (T) -> Unit,
) {
    Box(modifier = modifier, contentAlignment = contentAlignment) {
        others.distinct().filter { it != current }.forEach { other ->
            Box(Modifier.clearAndSetSemantics {}.measuredOnly()) { content(other) }
        }
        content(current)
    }
}

private fun Modifier.measuredOnly(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) {}
}
