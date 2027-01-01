package com.marian1x.agesofsiege.engine

import com.google.android.filament.Box
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.RenderableManager
import com.google.android.filament.VertexBuffer
import com.google.android.filament.filamat.MaterialBuilder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Flat shapes over the 3D picture: life bars, badges above towers, arrows at the gates. They are part of the picture
 * itself, so they can't lag behind it while the camera moves, as anything drawn by the user interface does.
 *
 * Everything is given in pixels of the 3D surface and lasts for one frame: [begin], shapes, [end].
 */
class MarkerLayer(private val r3d: Renderer3D) {
    private val engine = r3d.engine
    private val material = r3d.compile(
        MaterialBuilder()
            .name("marker")
            .require(MaterialBuilder.VertexAttribute.COLOR)
            .vertexDomain(MaterialBuilder.VertexDomain.VIEW)
            .shading(MaterialBuilder.Shading.UNLIT)
            .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
            .doubleSided(true)
            .depthWrite(false)
            .depthCulling(false)
            .material(
                """
                void material(inout MaterialInputs material) {
                    prepareMaterial(material);
                    vec4 c = getColor();
                    material.baseColor = vec4(c.rgb * c.a, c.a);
                }
                """.trimIndent(),
            ),
    )

    private val vertices = VertexBuffer.Builder()
        .bufferCount(1)
        .vertexCount(MAX_QUADS * 4)
        .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, STRIDE)
        .attribute(VertexBuffer.VertexAttribute.COLOR, 0, VertexBuffer.AttributeType.UBYTE4, 12, STRIDE)
        .normalized(VertexBuffer.VertexAttribute.COLOR)
        .build(engine)
    private val indices = IndexBuffer.Builder().indexCount(MAX_QUADS * 6).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine).also {
        val b = ByteBuffer.allocateDirect(MAX_QUADS * 12).order(ByteOrder.nativeOrder())
        for (q in 0 until MAX_QUADS) for (i in CORNERS) b.putShort((q * 4 + i).toShort())
        b.flip()
        it.setBuffer(engine, b)
    }

    /** The driver still reads the buffers of the last frames while the next one is being written. */
    private val buffers = Array(5) { ByteBuffer.allocateDirect(MAX_QUADS * 4 * STRIDE).order(ByteOrder.nativeOrder()) }
    private var turn = 0
    private var out = buffers[0]
    private var quads = 0
    private val entity = EntityManager.get().create()
    private var shown = false
    private var w = 1f
    private var h = 1f
    private var halfW = 1f
    private var halfH = 1f

    init {
        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0f, 0f, 1e4f, 1e4f, 1e4f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vertices, indices, 0, 6)
            .material(0, material.createInstance())
            .culling(false)
            .castShadows(false)
            .receiveShadows(false)
            .priority(7)
            .build(engine, entity)
    }

    fun begin() {
        turn = (turn + 1) % buffers.size
        out = buffers[turn]
        out.clear()
        quads = 0
        w = r3d.width.toFloat()
        h = r3d.height.toFloat().coerceAtLeast(1f)
        // The shapes lie on a plane right before the camera, so they follow whatever Filament does with the picture.
        halfH = r3d.tanHalfFov * DISTANCE
        halfW = halfH * w / h
    }

    fun end() {
        val show = quads > 0
        if (show != shown) {
            shown = show
            if (show) r3d.scene.addEntity(entity) else r3d.scene.remove(entity)
        }
        if (!show) return
        out.flip()
        vertices.setBufferAt(engine, 0, out)
        val rm = engine.renderableManager
        rm.setGeometryAt(rm.getInstance(entity), 0, RenderableManager.PrimitiveType.TRIANGLES, vertices, indices, 0, quads * 6)
    }

    private fun corner(x: Float, y: Float, argb: Int) {
        out.putFloat((x / w * 2f - 1f) * halfW).putFloat((1f - y / h * 2f) * halfH).putFloat(-DISTANCE)
        out.put(LINEAR[argb shr 16 and 255]).put(LINEAR[argb shr 8 and 255]).put(LINEAR[argb and 255]).put((argb ushr 24).toByte())
    }

    /** Four corners in order around the shape. [argb] is an ordinary screen colour with its opacity. */
    fun quad(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, argb: Int) {
        if (quads == MAX_QUADS) return
        quads++
        corner(x0, y0, argb)
        corner(x1, y1, argb)
        corner(x2, y2, argb)
        corner(x3, y3, argb)
    }

    fun triangle(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, argb: Int) = quad(x0, y0, x1, y1, x2, y2, x2, y2, argb)

    /** A bar with cut corners of size [cut]. */
    fun bar(left: Float, top: Float, width: Float, height: Float, argb: Int, cut: Float = 0f) {
        if (width <= 0f) return
        val r = left + width
        val b = top + height
        val c = min(cut, min(width, height) / 2f)
        if (c < 0.5f) return quad(left, top, r, top, r, b, left, b, argb)
        quad(left + c, top, r - c, top, r, top + c, left, top + c, argb)
        quad(left, top + c, r, top + c, r, b - c, left, b - c, argb)
        quad(left, b - c, r, b - c, r - c, b, left + c, b, argb)
    }

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float, argb: Int) {
        val l = hypot(x1 - x0, y1 - y0)
        if (l < 0.01f) return
        val nx = (y0 - y1) / l * width / 2f
        val ny = (x1 - x0) / l * width / 2f
        quad(x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny, argb)
    }

    fun oval(x: Float, y: Float, rx: Float, ry: Float, argb: Int) {
        for (i in 0 until ROUND / 2) {
            val a = i * 2
            quad(x, y, x + COS[a] * rx, y + SIN[a] * ry, x + COS[a + 1] * rx, y + SIN[a + 1] * ry, x + COS[a + 2] * rx, y + SIN[a + 2] * ry, argb)
        }
    }

    fun circle(x: Float, y: Float, r: Float, argb: Int) = oval(x, y, r, r, argb)

    fun hoop(x: Float, y: Float, r: Float, width: Float, argb: Int) {
        val a = r - width / 2f
        val b = r + width / 2f
        for (i in 0 until ROUND) {
            quad(x + COS[i] * a, y + SIN[i] * a, x + COS[i] * b, y + SIN[i] * b, x + COS[i + 1] * b, y + SIN[i + 1] * b, x + COS[i + 1] * a, y + SIN[i + 1] * a, argb)
        }
    }

    internal fun destroy() {
        r3d.scene.remove(entity)
        engine.destroyEntity(entity)
        EntityManager.get().destroy(entity)
        engine.destroyVertexBuffer(vertices)
        engine.destroyIndexBuffer(indices)
    }

    private companion object {
        const val MAX_QUADS = 6000
        const val STRIDE = 16
        const val DISTANCE = 2f
        const val ROUND = 20
        val CORNERS = intArrayOf(0, 1, 2, 0, 2, 3)
        val COS = FloatArray(ROUND + 1) { cos(it * MeshBuilder.TAU / ROUND) }
        val SIN = FloatArray(ROUND + 1) { sin(it * MeshBuilder.TAU / ROUND) }
        val LINEAR = ByteArray(256) { (MeshBuilder.srgbToLinear(it) * 255f + 0.5f).toInt().toByte() }
    }
}
