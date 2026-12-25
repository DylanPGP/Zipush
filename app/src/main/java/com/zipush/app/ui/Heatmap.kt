package com.zipush.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zipush.app.core.Heat

@Composable
fun rememberHeat(c: com.zipush.app.AppContainer, owner: String, name: String, stamp: String?): List<Int>? {
    val version by c.heat.version.collectAsState()
    val blank = remember { Heat.daily(emptyList(), java.time.LocalDate.now(), com.zipush.app.data.HeatStore.WEEKS) }
    var days by remember(owner, name) { mutableStateOf<List<Int>?>(c.heat.cached("$owner/$name") ?: blank) }
    LaunchedEffect(owner, name, stamp, version) { if (owner.isNotEmpty()) days = c.heat.load(owner, name, stamp) }
    return days
}

@Composable
fun HeatGrid(
    counts: List<Int>,
    accent: Color,
    empty: Color,
    modifier: Modifier = Modifier,
    weeks: Int = 26,
    height: Dp = 84.dp
) {
    val shown = counts.takeLast(weeks * 7)
    val levels = remember(shown) { Heat.levels(shown) }
    val cols = (levels.size + 6) / 7
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (cols == 0) return@Canvas
        val gap = 3.dp.toPx()
        val cell = minOf((size.width - gap * (cols - 1)) / cols, (size.height - gap * 6) / 7).coerceAtLeast(1f)
        val totalW = cell * cols + gap * (cols - 1)
        val x0 = (size.width - totalW) / 2f
        for (i in levels.indices) {
            val col = i / 7
            val row = i % 7
            if (shown[i] < 0) continue
            val lv = levels[i]
            val color = if (lv == 0) empty else lerp(empty, accent, 0.25f + 0.75f * (lv / 4f))
            drawRoundRect(
                color,
                topLeft = Offset(x0 + col * (cell + gap), row * (cell + gap)),
                size = Size(cell, cell),
                cornerRadius = CornerRadius(cell * 0.28f)
            )
        }
    }
}
