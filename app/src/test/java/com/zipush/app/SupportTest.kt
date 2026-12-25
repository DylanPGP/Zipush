package com.zipush.app

import com.zipush.app.ui.Support
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportTest {
    private val b32 = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"

    private fun polymod(values: List<Int>): Int {
        val gen = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
        var chk = 1
        for (v in values) {
            val top = chk ushr 25
            chk = ((chk and 0x1ffffff) shl 5) xor v
            for (i in 0 until 5) if ((top ushr i) and 1 == 1) chk = chk xor gen[i]
        }
        return chk
    }

    @Test fun bitcoinAddressIsValidBech32m() {
        val a = Support.BITCOIN
        assertTrue(a.startsWith("bc1p")); assertEquals(62, a.length)
        val data = a.substring(3).map { b32.indexOf(it).also { i -> assertTrue("bad char $it", i >= 0) } }
        val hrp = "bc"
        val exp = hrp.map { it.code shr 5 } + 0 + hrp.map { it.code and 31 }
        assertEquals(0x2bc830a3, polymod(exp + data))
    }

    @Test fun moneroAddressLooksRight() {
        val m = Support.MONERO
        assertEquals(95, m.length)
        assertTrue(m.all { it in "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz" })
        assertTrue(m[0] == '4' || m[0] == '8')
    }

    @Test fun creatorUrlIsGithubHttps() { assertEquals("https://github.com/DylanPGP", Support.CREATOR_URL) }
}
