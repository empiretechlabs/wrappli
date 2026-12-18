package net.wzmn.wrappli.webmanifest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCookiesTest {
    private val site = "https://www.netflix.com/browse"

    @Test fun emptyIsNull() {
        assertNull(SessionCookies.normalize(null))
        assertNull(SessionCookies.normalize("  "))
        assertTrue(SessionCookies.parse("", site).isEmpty())
    }

    @Test fun cookieHeader() {
        val rows = SessionCookies.parse("NetflixId=abc; SecureNetflixId=xyz", site)
        assertEquals(2, rows.size)
        assertTrue(rows[0].setCookie.startsWith("NetflixId=abc"))
        assertEquals("https://www.netflix.com", rows[0].url)
    }

    @Test fun jsonCookieEditor() {
        val json = """[{"name":"NetflixId","value":"tok","domain":".netflix.com","path":"/","secure":true,"httpOnly":true}]"""
        val rows = SessionCookies.parse(json, site)
        assertEquals(1, rows.size)
        assertEquals("https://netflix.com/", rows[0].url)
        assertTrue(rows[0].setCookie.contains("NetflixId=tok"))
        assertTrue(rows[0].setCookie.contains("Domain=.netflix.com"))
        assertTrue(rows[0].setCookie.contains("Secure"))
    }

    @Test fun netscapeLine() {
        val line = ".netflix.com\tTRUE\t/\tTRUE\t0\tNetflixId\tabc"
        val rows = SessionCookies.parse(line, site)
        assertEquals(1, rows.size)
        assertTrue(rows[0].setCookie.startsWith("NetflixId=abc"))
    }
}
