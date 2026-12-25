package com.zipush.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.zipush.app.R
import kotlinx.coroutines.withContext

private object AlwaysAnimate : MotionDurationScale {
    override val scaleFactor = 1f
}

@Composable
fun RefreshButton(busy: Boolean, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val angle = remember { Animatable(0f) }
    val working by rememberUpdatedState(busy)
    var turning by remember { mutableStateOf(false) }
    LaunchedEffect(busy) { if (busy) turning = true }
    LaunchedEffect(turning) {
        if (!turning) return@LaunchedEffect
        withContext(AlwaysAnimate) {
            do {
                angle.animateTo(360f, tween(750, easing = LinearEasing))
                angle.snapTo(0f)
            } while (working)
        }
        turning = false
    }
    IconButton(onClick = {
        if (!busy) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            turning = true
            onClick()
        }
    }) {
        Icon(Icons.Default.Refresh, stringResource(R.string.refresh), Modifier.graphicsLayer { rotationZ = angle.value })
    }
}
