package com.zipush.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.zipush.app.ui.theme.DarkCode
import com.zipush.app.ui.theme.LightCode
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    private fun ratio(a: Color, b: Color): Double {
        val x = a.luminance().toDouble(); val y = b.luminance().toDouble()
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }
    private fun ok(name: String, fg: Color, bg: Color) = assertTrue("$name %.2f".format(ratio(fg.compositeOver(bg), bg)), ratio(fg.compositeOver(bg), bg) >= 4.5)

    private val darkBg = Color.Black
    private val lightBg = Color.White

    @Test fun codeColors() {
        for ((n, c, bg) in listOf(Triple("dark", DarkCode, darkBg), Triple("light", LightCode, lightBg))) {
            mapOf("keyword" to c.keyword, "type" to c.type, "string" to c.string, "number" to c.number, "comment" to c.comment, "heading" to c.heading,
                "bold" to c.bold, "code" to c.code, "key" to c.key, "punct" to c.punct, "link" to c.link, "meta" to c.meta)
                .forEach { (k, v) -> ok("$n $k", v, bg) }
        }
    }

    @Test fun monochromeTheme() {
        val darkSurfaces = listOf(Color.Black, Color(0xFF0A0A0A), Color(0xFF141414), Color(0xFF1C1C1C), Color(0xFF262626))
        val lightSurfaces = listOf(Color.White, Color(0xFFFAFAFA), Color(0xFFF5F5F5), Color(0xFFEDEDED), Color(0xFFE3E3E3))
        for (bg in darkSurfaces) { ok("dark text on $bg", Color.White, bg); ok("dark secondary on $bg", Color(0xFFBDBDBD), bg) }
        for (bg in lightSurfaces) { ok("light text on $bg", Color.Black, bg); ok("light secondary on $bg", Color(0xFF454545), bg) }
        ok("dark button", Color.Black, Color.White)
        ok("light button", Color.White, Color.Black)

        assertTrue(ratio(Color(0xFF8A8A8A), Color.Black) >= 3.0)
        assertTrue(ratio(Color(0xFF707070), Color.White) >= 3.0)
    }
}
