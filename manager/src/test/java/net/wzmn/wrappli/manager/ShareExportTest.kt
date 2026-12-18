package net.wzmn.wrappli.manager

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareExportTest {
    @Test
    fun baseName_sanitizes() {
        assertEquals("DiceOdds", ShareExport.baseName("DiceOdds"))
        assertEquals("My_App", ShareExport.baseName("My App!"))
        assertEquals("app", ShareExport.baseName("!!!"))
        assertEquals("a".repeat(40), ShareExport.baseName("a".repeat(50)))
    }
}
