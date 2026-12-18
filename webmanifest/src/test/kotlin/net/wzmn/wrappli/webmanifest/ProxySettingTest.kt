package net.wzmn.wrappli.webmanifest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxySettingTest {
    @Test
    fun hostPortDefaultsHttp8080() {
        val p = ProxySetting.parse("1.2.3.4:3128")!!
        assertEquals("1.2.3.4", p.host)
        assertEquals(3128, p.port)
        assertEquals("http://1.2.3.4:3128", ProxySetting.normalize("1.2.3.4:3128"))
    }

    @Test
    fun socksAndAuth() {
        val n = ProxySetting.normalize("socks5://u:p@proxy.example:1080")!!
        assertEquals("socks5://u:p@proxy.example:1080", n)
        val p = ProxySetting.parse(n)!!
        assertTrue(p.socks)
        assertEquals("u", p.user)
        assertEquals("p", p.pass)
    }

    @Test
    fun blankAndBad() {
        assertNull(ProxySetting.normalize("  "))
        assertNull(ProxySetting.normalize("://"))
        assertNull(ProxySetting.normalize("no spaces allowed.com:80"))
    }
}
