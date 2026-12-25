package com.zipush.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zipush.app.R
import kotlinx.coroutines.launch

@Composable
fun JumpButtons(list: LazyListState, minItems: Int = 15) {
    val scope = rememberCoroutineScope()
    val up by remember(list) { derivedStateOf { list.layoutInfo.totalItemsCount >= minItems && list.canScrollBackward } }
    val down by remember(list) { derivedStateOf { list.layoutInfo.totalItemsCount >= minItems && list.canScrollForward } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedVisibility(up, enter = fadeIn(), exit = fadeOut()) {
            Round(Icons.Default.KeyboardArrowUp, R.string.jump_top) { scope.launch { list.animateScrollToItem(0) } }
        }
        AnimatedVisibility(down, enter = fadeIn(), exit = fadeOut()) {
            Round(Icons.Default.KeyboardArrowDown, R.string.jump_end) { scope.launch { list.animateScrollToItem(list.layoutInfo.totalItemsCount - 1) } }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, stringResource(label), tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp)) }
}
