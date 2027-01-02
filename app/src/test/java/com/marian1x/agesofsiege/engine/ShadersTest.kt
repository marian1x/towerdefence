package com.marian1x.agesofsiege.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ShadersTest {
    /** Otherwise every phone compiles them at every new version, which froze the game for seconds. Run tools/shaders.py. */
    @Test
    fun `the app ships exactly the compiled form of its shaders`() {
        val shipped = File("src/main/assets/shaders").list().orEmpty().sorted()
        assertEquals(Shaders.all.map { it.file }.sorted(), shipped)
    }
}
