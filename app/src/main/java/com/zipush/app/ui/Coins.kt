package com.zipush.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zipush.app.R

enum class Coin(val title: String, val ticker: String, val brand: Color, val logo: Int) {
    Bitcoin("Bitcoin", "BTC", Color(0xFFF7931A), R.drawable.ic_coin_btc),
    Monero("Monero", "XMR", Color(0xFFFF6600), R.drawable.ic_coin_xmr)
}

@Composable
fun CoinBadge(coin: Coin, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Image(painterResource(coin.logo), contentDescription = coin.title, modifier = modifier.size(size))
}

@Composable
fun CoinCard(coin: Coin, address: String, onCopied: () -> Unit = {}) {
    val context = LocalContext.current
    val base = MaterialTheme.colorScheme.surfaceContainer
    val shape = RoundedCornerShape(26.dp)
    val strong = MaterialTheme.colorScheme.onSurface
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(lerp(base, coin.brand, 0.20f), base)))
            .border(1.dp, coin.brand.copy(alpha = 0.45f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CoinBadge(coin, 46.dp)
            Column(Modifier.weight(1f)) {
                Text(coin.title, style = MaterialTheme.typography.titleLarge)
                Text(coin.ticker, style = MaterialTheme.typography.labelMedium, color = soft)
            }
        }
        val grouped = buildAnnotatedString {
            val chunks = address.chunked(4)
            chunks.forEachIndexed { i, ch ->
                val edge = i < 2 || i >= chunks.size - 2
                withStyle(SpanStyle(color = if (edge) strong else soft, fontWeight = if (edge) FontWeight.Bold else FontWeight.Normal)) { append(ch) }
                if (i != chunks.lastIndex) append(" ")
            }
        }
        Text(
            grouped,
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, lineHeight = 22.sp)
        )
        Button(
            onClick = { copyText(context, address); onCopied() },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = coin.brand, contentColor = Color(0xFF111111)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.about_copy_address), fontWeight = FontWeight.SemiBold)
        }
    }
}
