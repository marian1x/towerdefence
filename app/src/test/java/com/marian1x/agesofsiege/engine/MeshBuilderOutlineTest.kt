package com.marian1x.agesofsiege.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cartoon outline shell must face inward (so single-sided culling leaves only the rim) and sit outside. */
class MeshBuilderOutlineTest {

    private fun check(name: String, cx: Float, cy: Float, cz: Float, t: Float, build: MeshBuilder.() -> Unit) {
        val src = MeshBuilder().apply(build)
        val ink = MeshBuilder()
        src.outlineInto(ink, 0, t)
        assertEquals("$name: one shell triangle per source triangle", src.vertexCount, ink.vertexCount)
        val p = ink.positions
        var i = 0
        while (i < ink.vertexCount) {
            val ax = p[i * 3]; val ay = p[i * 3 + 1]; val az = p[i * 3 + 2]
            val ux = p[i * 3 + 3] - ax; val uy = p[i * 3 + 4] - ay; val uz = p[i * 3 + 5] - az
            val vx = p[i * 3 + 6] - ax; val vy = p[i * 3 + 7] - ay; val vz = p[i * 3 + 8] - az
            val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
            val fx = (ax + p[i * 3 + 3] + p[i * 3 + 6]) / 3f - cx
            val fy = (ay + p[i * 3 + 4] + p[i * 3 + 7]) / 3f - cy
            val fz = (az + p[i * 3 + 5] + p[i * 3 + 8]) / 3f - cz
            assertTrue("$name: shell face ${i / 3} must face inward", nx * fx + ny * fy + nz * fz < 0f)
            i += 3
        }
        for (k in 0..2) {
            assertTrue("$name: shell grows (min $k)", ink.minB[k] < src.minB[k] - t * 0.5f)
            assertTrue("$name: shell grows (max $k)", ink.maxB[k] > src.maxB[k] + t * 0.5f)
        }
    }

    @Test fun icoBlob() = check("ico", 1f, 2f, 3f, 0.05f) {
        translate(1f, 2f, 3f)
        ico(0.5f, 0x3F8A32, 1, jitter = 0.16f, seed = 7, squashY = 0.86f)
    }

    @Test fun prismTrunk() = check("prism", 0f, 0.3f, 0f, 0.04f) {
        prism(6, 0.2f, 0.15f, 0f, 0.6f, 0x6B4A2E)
    }

    @Test fun coneTier() = check("cone", 0f, 0.3f, 0f, 0.04f) {
        prism(7, 0.5f, 0.02f, 0f, 0.6f, 0x2E5E48)
    }

    @Test fun box() = check("box", 0.5f, 0.17f, 0.5f, 0.02f) {
        box(0f, 0f, 0f, 1f, 0.34f, 1f, 0x6E4A2C)
    }
}
