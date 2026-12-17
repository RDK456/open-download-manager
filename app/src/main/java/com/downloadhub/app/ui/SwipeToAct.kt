package com.downloadhub.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Drag a row to the right and let go to run its main action (pause, resume or retry).
 * The same actions stay on the row's buttons, so nothing depends on finding the gesture.
 */
fun Modifier.swipeToAct(action: (() -> Unit)?): Modifier = if (action == null) this else composed {
    val current by rememberUpdatedState(action)
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    pointerInput(Unit) {
        val threshold = 96.dp.toPx()
        var dragged = 0f
        detectHorizontalDragGestures(
            onDragStart = { dragged = 0f },
            onDragCancel = { scope.launch { offset.animateTo(0f) } },
            onDragEnd = {
                if (dragged >= threshold) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    current()
                }
                scope.launch { offset.animateTo(0f) }
            }
        ) { change, amount ->
            change.consume()
            dragged = (dragged + amount).coerceIn(0f, threshold * 1.5f)
            val to = dragged
            scope.launch { offset.snapTo(to) }
        }
    }.graphicsLayer { translationX = offset.value }
}
