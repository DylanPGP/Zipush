package com.zipush.app

import com.zipush.app.core.Avatars
import com.zipush.app.core.LinkHeader
import com.zipush.app.ui.Support
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AvatarsAndLinksTest {
    @Test fun avatarAsksForOneSharedSize() {
        assertEquals("https://avatars.githubusercontent.com/u/1?v=4&s=400", Avatars.sized("https://avatars.githubusercontent.com/u/1?v=4"))
        assertEquals("https://avatars.githubusercontent.com/u/1?s=400", Avatars.sized("https://avatars.githubusercontent.com/u/1"))
        assertEquals("https://avatars.githubusercontent.com/u/1?v=4&s=400", Avatars.sized("https://avatars.githubusercontent.com/u/1?s=40&v=4"))
        assertEquals("https://example.com/a.png", Avatars.sized("https://example.com/a.png"))
        assertNull(Avatars.sized("")); assertNull(Avatars.sized(null)); assertNull(Avatars.sized("null"))
    }

    @Test fun avatarFallsBackToTheLogin() {
        assertEquals("https://avatars.githubusercontent.com/DylanPGP?s=400", Avatars.of("", "DylanPGP"))
        assertEquals("https://avatars.githubusercontent.com/u/1?v=4&s=400", Avatars.of("https://avatars.githubusercontent.com/u/1?v=4", "DylanPGP"))
        assertNull(Avatars.of(null, "../x")); assertNull(Avatars.of(null, null))
    }

    @Test fun ipv4GoesFirst() {
        val v6 = java.net.InetAddress.getByName("2606:50c0:8000::154"); val v4 = java.net.InetAddress.getByName("185.199.108.133")
        val dns = com.zipush.app.core.Ipv4First(object : okhttp3.Dns { override fun lookup(hostname: String) = listOf(v6, v4) })
        assertEquals(listOf(v4, v6), dns.lookup("x"))
    }

    @Test fun initials() {
        assertEquals("D", Avatars.initial(" dylan")); assertEquals("Ж", Avatars.initial("жук")); assertEquals("", Avatars.initial("  "))
        assertEquals("😀", Avatars.initial("😀x"))
    }

    @Test fun lastPageFromLinkHeader() {
        val h = "<https://api.github.com/repositories/1/tags?per_page=1&page=2>; rel=\"next\", <https://api.github.com/repositories/1/tags?per_page=1&page=57>; rel=\"last\""
        assertEquals(57, LinkHeader.lastPage(h))
        assertNull(LinkHeader.lastPage(null)); assertNull(LinkHeader.lastPage("<https://x/?per_page=1&page=2>; rel=\"next\""))
    }

    @Test fun projectUrl() { assertEquals("https://github.com/DylanPGP/Zipush", Support.PROJECT_URL) }
}
