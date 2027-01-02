package com.marian1x.agesofsiege.engine

import com.google.android.filament.filamat.MaterialBuilder
import com.marian1x.agesofsiege.BuildConfig
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * The source of a material. Turning it into something Filament can use takes up to a second on a phone, so the app
 * ships the results in assets/shaders. Their names carry a fingerprint of the source: a changed shader never meets an
 * old file, it is compiled on the device instead until tools/shaders.py has fetched the new one.
 */
internal class Shader(val name: String) {
    private val steps = ArrayList<(MaterialBuilder) -> Unit>()
    private val text = StringBuilder(BuildConfig.FILAMENT)

    private fun step(what: String, apply: (MaterialBuilder) -> Unit) = also {
        text.append('|').append(what.replace("\r", ""))
        steps += apply
    }

    fun require(a: MaterialBuilder.VertexAttribute) = step("require $a") { it.require(a) }
    fun variable(v: MaterialBuilder.Variable, name: String) = step("variable $v $name") { it.variable(v, name) }
    fun uniformParameter(t: MaterialBuilder.UniformType, name: String) = step("uniform $t $name") { it.uniformParameter(t, name) }
    fun uniforms(t: MaterialBuilder.UniformType, vararg names: String) = also { for (n in names) uniformParameter(t, n) }
    fun samplerParameter(t: MaterialBuilder.SamplerType, f: MaterialBuilder.SamplerFormat, p: MaterialBuilder.ParameterPrecision, name: String) =
        step("sampler $t $f $p $name") { it.samplerParameter(t, f, p, name) }
    fun sampler(name: String) = samplerParameter(MaterialBuilder.SamplerType.SAMPLER_2D, MaterialBuilder.SamplerFormat.FLOAT, MaterialBuilder.ParameterPrecision.MEDIUM, name)
    fun highSampler(name: String) = samplerParameter(MaterialBuilder.SamplerType.SAMPLER_2D, MaterialBuilder.SamplerFormat.FLOAT, MaterialBuilder.ParameterPrecision.HIGH, name)
    fun shading(s: MaterialBuilder.Shading) = step("shading $s") { it.shading(s) }
    fun blending(b: MaterialBuilder.BlendingMode) = step("blending $b") { it.blending(b) }
    fun vertexDomain(d: MaterialBuilder.VertexDomain) = step("domain $d") { it.vertexDomain(d) }
    fun doubleSided(on: Boolean) = step("doubleSided $on") { it.doubleSided(on) }
    fun depthWrite(on: Boolean) = step("depthWrite $on") { it.depthWrite(on) }
    fun depthCulling(on: Boolean) = step("depthCulling $on") { it.depthCulling(on) }
    fun materialVertex(code: String) = step("vertex $code") { it.materialVertex(code) }
    fun material(code: String) = step("fragment $code") { it.material(code) }

    /** Name of the compiled file. */
    val file: String by lazy {
        val hash = MessageDigest.getInstance("SHA-256").digest(text.toString().toByteArray())
        name + "-" + hash.take(5).joinToString("") { "%02x".format(it) } + ".filamat"
    }

    /** The slow way. */
    fun compile(): ByteBuffer {
        MaterialBuilder.init()
        try {
            val b = MaterialBuilder().name(name)
            for (s in steps) s(b)
            val pkg = b.platform(MaterialBuilder.Platform.MOBILE).targetApi(MaterialBuilder.TargetApi.OPENGL).build()
            check(pkg.isValid) { "Material $name does not compile" }
            return pkg.buffer
        } finally {
            MaterialBuilder.shutdown()
        }
    }
}

/** Every material of the game. After a change here run tools/shaders.py (see docs/ART_PIPELINE.md). */
internal object Shaders {
    /** Everything painted by its vertices alone. */
    val LIT = Shader("vertexColorLit")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .shading(MaterialBuilder.Shading.LIT)
        .doubleSided(true)
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec3 c = getColor().rgb * materialParams.tint.rgb;
                material.baseColor = vec4(mix(c, vec3(1.0, 0.92, 0.85), materialParams.flash), 1.0);
                material.roughness = 0.78;
                material.metallic = 0.0;
                material.reflectance = 0.35;
            }
            """.trimIndent()
        )

    val METAL = Shader("vertexColorMetal")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .shading(MaterialBuilder.Shading.LIT)
        .doubleSided(true)
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec3 c = getColor().rgb * materialParams.tint.rgb;
                material.baseColor = vec4(mix(c, vec3(1.0, 0.95, 0.86), materialParams.flash), 1.0);
                material.roughness = 0.28;
                material.metallic = 0.78;
                material.reflectance = 0.65;
            }
            """.trimIndent()
        )

    val CRYSTAL = Shader("vertexColorCrystal")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .shading(MaterialBuilder.Shading.LIT)
        .doubleSided(true)
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec3 c = getColor().rgb * materialParams.tint.rgb;
                material.baseColor = vec4(mix(c, vec3(0.95, 0.99, 1.0), materialParams.flash), 1.0);
                material.roughness = 0.14;
                material.metallic = 0.08;
                material.reflectance = 0.92;
                material.emissive = vec4(c * 0.28, 0.0);
            }
            """.trimIndent()
        )

    val GLOW = Shader("glow")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .shading(MaterialBuilder.Shading.UNLIT)
        .doubleSided(true)
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                material.baseColor = vec4(getColor().rgb * materialParams.tint.rgb * (1.0 + materialParams.flash), 1.0);
            }
            """.trimIndent()
        )

    val GHOST = Shader("ghost")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .shading(MaterialBuilder.Shading.UNLIT)
        .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
        .doubleSided(true)
        .depthWrite(false)
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec4 c = vec4(getColor().rgb * materialParams.tint.rgb, materialParams.tint.a);
                material.baseColor = vec4(c.rgb * c.a, c.a);
            }
            """.trimIndent()
        )

    /** The sea around the island, with foam at the coast. */
    val WATER = Shader("water")
        .variable(MaterialBuilder.Variable.CUSTOM0, "pos")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "deepColor")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "shallowColor")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "foamColor")
        .shading(MaterialBuilder.Shading.LIT)
        .materialVertex(
            """
            void materialVertex(inout MaterialVertexInputs material) {
                material.pos = getPosition();
            }
            """.trimIndent()
        )
        .material(
            """
            void material(inout MaterialInputs material) {
                vec3 p = variable_pos.xyz;
                float t = getUserTime().x;
                float a = sin(p.x * 1.5 + t * 1.4) * 0.45 + sin((p.x + p.z) * 0.85 + t * 0.8) * 0.35 + sin(p.z * 2.4 - t * 1.7) * 0.2;
                float b = cos(p.z * 1.4 - t * 1.2) * 0.45 + cos((p.x - p.z) * 1.05 - t * 0.95) * 0.35 + cos(p.x * 2.1 + t * 1.5) * 0.2;
                material.normal = normalize(vec3(a * 0.085, b * 0.085, 1.0));
                prepareMaterial(material);
                // Distance outside the island box (-2.2..28.2, -2.2..18.2) creates coastal shallows & animated foam.
                vec2 center = vec2(13.0, 8.0);
                vec2 halfExt = vec2(15.2, 10.2);
                vec2 q = abs(p.xz - center) - halfExt;
                float edgeDist = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0);
                float shallow = exp(-max(edgeDist, 0.0) * 0.22);
                float waveFoam = smoothstep(0.55, 0.92, sin(edgeDist * 2.8 - t * 2.4 + a * 1.3));
                float foam = clamp(exp(-max(edgeDist, 0.0) * 0.95) * 0.65 + exp(-max(edgeDist, 0.0) * 0.45) * waveFoam * 0.38, 0.0, 1.0);
                vec3 deepCol = materialParams.deepColor.rgb;
                vec3 shallowCol = materialParams.shallowColor.rgb;
                vec3 foamCol = materialParams.foamColor.rgb;
                float emStrength = materialParams.foamColor.a;
                vec3 col = mix(deepCol, shallowCol, shallow);
                col = mix(col, foamCol, foam * 0.72);
                material.baseColor = vec4(col, 1.0);
                material.roughness = mix(0.11, 0.45, foam);
                material.metallic = 0.0;
                material.reflectance = mix(0.85, 0.35, foam);
                if (emStrength > 0.001) {
                    float glowMask = clamp(foam * 0.85 + shallow * 0.45 + waveFoam * 0.25, 0.0, 1.2);
                    material.emissive = vec4(foamCol * glowMask * emStrength, 0.0);
                }
            }
            """.trimIndent()
        )

    /** White ceramic whose [MeshBuilder.neon] colors shine by themselves. */
    val NEON = Shader("neon")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .shading(MaterialBuilder.Shading.LIT)
        .doubleSided(true)
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec3 c = getColor().rgb * materialParams.tint.rgb;
                float light = 1.0 - getColor().a;
                highp vec3 p = getUserWorldPosition();
                float pulse = 0.9 + 0.1 * sin(getUserTime().x * 2.2 + p.x * 0.8 + p.z * 0.5);
                material.baseColor = vec4(mix(c * (1.0 - 0.45 * light), vec3(1.0), materialParams.flash), 1.0);
                material.roughness = mix(0.34, 0.6, light);
                material.metallic = 0.0;
                material.reflectance = 0.5;
                material.emissive = vec4(c * light * 0.95 * pulse, 0.0);
            }
            """.trimIndent()
        )

    /** Grass, reeds and trees that sway in the wind. */
    val FOLIAGE = Shader("foliage")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "wind")
        .shading(MaterialBuilder.Shading.LIT)
        .doubleSided(false)
        .materialVertex(
            """
            void materialVertex(inout MaterialVertexInputs material) {
                vec3 p = getPosition().xyz;
                float t = getUserTime().x;
                float bend = clamp(p.y * 3.2, 0.0, 1.4);
                bend *= bend;
                float gust = sin(t * 0.55 + p.x * 0.21 - p.z * 0.13) * 0.5 + 0.5;
                float w = sin(t * 1.9 + p.x * 1.1 + p.z * 0.7) * 0.65 + sin(t * 3.3 + p.x * 2.7 - p.z * 1.9) * 0.2;
                float s = materialParams.wind * bend * (0.35 + 0.65 * gust);
                material.worldPosition.x += (w * 0.05 + 0.03 * gust) * s;
                material.worldPosition.z += w * 0.032 * s;
            }
            """.trimIndent()
        )
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec3 c = getColor().rgb * materialParams.tint.rgb;
                material.baseColor = vec4(mix(c, vec3(1.0, 0.92, 0.85), materialParams.flash), 1.0);
                material.roughness = 0.85;
                material.metallic = 0.0;
                material.reflectance = 0.3;
            }
            """.trimIndent()
        )

    /** Banners: the cloth ripples more the farther it is from the pole (local +X). */
    val CLOTH = Shader("cloth")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .shading(MaterialBuilder.Shading.LIT)
        .doubleSided(true)
        .materialVertex(
            """
            void materialVertex(inout MaterialVertexInputs material) {
                vec3 p = getPosition().xyz;
                float t = getUserTime().x;
                float k = clamp(p.x / 0.62, 0.0, 1.0);
                float phase = material.worldPosition.x * 1.3 + material.worldPosition.z * 0.7;
                float wave = sin(t * 5.2 - p.x * 9.0 + phase) * 0.075 + sin(t * 8.1 - p.x * 15.0 + p.y * 6.0) * 0.022;
                float lift = cos(t * 4.3 - p.x * 7.0 + phase) * 0.018;
                vec4 off = getWorldFromModelMatrix() * vec4(-k * 0.05, lift * k, wave * k, 0.0);
                material.worldPosition.xyz += off.xyz;
            }
            """.trimIndent()
        )
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec3 c = getColor().rgb * materialParams.tint.rgb;
                material.baseColor = vec4(mix(c, vec3(1.0, 0.92, 0.85), materialParams.flash), 1.0);
                material.roughness = 0.9;
                material.metallic = 0.0;
                material.reflectance = 0.3;
            }
            """.trimIndent()
        )

    /** Contact shadows and scorch marks. */
    val DECAL = Shader("decal")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .shading(MaterialBuilder.Shading.UNLIT)
        .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
        .doubleSided(true)
        .depthWrite(false)
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                float a = materialParams.tint.a * getColor().r;
                material.baseColor = vec4(materialParams.tint.rgb * a, a);
            }
            """.trimIndent()
        )

    /**
     * Smoke, dust and fire: a soft lumpy cloud on a square that faces the camera (see [Renderer3D.setBillboard]).
     * "seed" gives every cloud a shape of its own and lets it churn, "heat" 1 = it burns instead of being lit by the day.
     */
    val VAPOR = Shader("vapor")
        .variable(MaterialBuilder.Variable.CUSTOM0, "at")
        .require(MaterialBuilder.VertexAttribute.COLOR)
        .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "tint")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "flash")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "seed")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "heat")
        .shading(MaterialBuilder.Shading.UNLIT)
        .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
        .doubleSided(true)
        .depthWrite(false)
        .materialVertex(
            """
            void materialVertex(inout MaterialVertexInputs material) {
                material.at = getPosition();
            }
            """.trimIndent()
        )
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                vec2 q = variable_at.xy;
                float s = materialParams.seed;
                float heat = materialParams.heat;
                float lumps = sin(q.x * 4.7 + s) * sin(q.y * 4.1 + s * 1.7) + 0.5 * sin(q.x * 8.3 - s * 1.3 + q.y * 3.0) * sin(q.y * 9.1 + s * 0.7);
                float edge = 0.8 + 0.13 * lumps;
                float r = length(q);
                float a = (1.0 - smoothstep(edge - mix(0.42, 0.3, heat), edge, r)) * materialParams.tint.a;
                vec3 smoke = materialParams.tint.rgb * (0.82 + 0.26 * q.y - 0.1 * q.x + 0.1 * lumps);
                vec3 fire = mix(materialParams.tint.rgb, vec3(1.0, 0.95, 0.8), smoothstep(0.7, 0.05, r / edge) * 0.75) * (1.0 + materialParams.flash);
                material.baseColor = vec4(mix(smoke, fire, heat) * a, a);
            }
            """.trimIndent()
        )

    /** Flat shapes over the picture, see [MarkerLayer]. */
    val MARKER = Shader("marker")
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
        )

    /** The battlefield floor, see [PaintedGround]. */
    val PAINTED_GROUND = Shader("paintedGround").highSampler("mask").sampler("detail")
        .uniforms(MaterialBuilder.UniformType.FLOAT4, "origin", "field")
        .uniforms(MaterialBuilder.UniformType.FLOAT, "clouds", "tech")
        .uniforms(
            MaterialBuilder.UniformType.FLOAT4,
            "grassDark", "grassLight", "dry", "forest", "road", "roadLight", "bank", "bankDark", "glow", "waterDeep", "waterShallow", "foam",
        )
        .shading(MaterialBuilder.Shading.LIT)
        .material(
            """
            void material(inout MaterialInputs material) {
                highp vec2 p = getUserWorldPosition().xz;
                highp vec4 m = texture(materialParams_mask, (p - materialParams.origin.xy) / materialParams.origin.zw);
                // Close-up strokes, a larger turned copy that breaks up the repetition, and broad sweeps.
                vec3 fine = texture(materialParams_detail, p * 0.125).rgb;
                vec3 mid = texture(materialParams_detail, vec2(p.y, -p.x) * 0.047 + 0.31).rgb;
                // (Bent out of line: noise this large would show its grid as straight edges.)
                vec2 bend = (mid.gr - 0.5) * 0.05;
                vec3 broad = texture(materialParams_detail, vec2(p.x + p.y, p.y - p.x) * 0.0143 + 0.17 + bend).rgb;
                highp float t = getUserTime().x;

                // Blades hang over the edges of roads and ponds; a slow wobble keeps the edges hand-drawn.
                // (Streets of the last age have ruler-straight edges.)
                float tech = materialParams.tech;
                float wobble = (mid.g - 0.5) * 0.3 * (1.0 - tech);
                float hang = fine.b * 0.12 * (1.0 - tech);
                float roadIn = -(m.r + wobble * 0.5 + hang);
                float pondIn = -(m.g + wobble * 1.15 + hang * 0.45);
                float inside = max(roadIn, pondIn);
                float aa = max(fwidth(m.r + m.g) * 0.7, 0.008);
                float sunk = smoothstep(-aa, aa, inside);
                float isPond = smoothstep(-0.02, 0.02, pondIn - roadIn);
                // The far side shows an earth bank, the near side only a thin dark lip.
                float farSide = smoothstep(0.35, -0.75, m.b);
                float bankW = mix(0.035, 0.15, farSide) * (0.8 + 0.4 * fine.g) + isPond * 0.03;

                // Meadow: broad light and dark sweeps, painted strokes, dry patches.
                float strokes = materialParams.grassDark.a;
                float sweep = smoothstep(0.36, 0.64, broad.r * 0.55 + mid.r * 0.45);
                vec3 grass = mix(materialParams.grassDark.rgb, materialParams.grassLight.rgb, sweep);
                grass = mix(grass, materialParams.dry.rgb, smoothstep(0.55, 0.7, broad.g) * materialParams.dry.a);
                vec2 beyond = max(materialParams.field.xy - p, p - materialParams.field.zw);
                float outside = smoothstep(-0.2, 2.6, max(beyond.x, beyond.y));
                grass = mix(grass, materialParams.forest.rgb, outside * 0.8);
                grass *= 1.0 + ((fine.r - 0.5) * 0.8 + (mid.r - 0.5) * 0.3) * strokes;
                // A plaza of big slabs, one to a tile, crossed by service channels with a line of running light.
                float aaP = max(fwidth(p.x) + fwidth(p.y), 0.004) * 0.6;
                highp vec2 cell = floor(p);
                vec2 toJoint = min(fract(p), 1.0 - fract(p));
                float tone = fract(sin(dot(cell, vec2(12.9898, 78.233))) * 437.585);
                float joint = 1.0 - smoothstep(0.012, 0.012 + aaP, min(toJoint.x, toJoint.y));
                vec3 plate = mix(materialParams.grassDark.rgb, materialParams.grassLight.rgb, clamp(0.28 + 0.34 * tone + (broad.r - 0.5) * 1.3, 0.0, 1.0));
                // Every slab is worn a little differently: some carry ribs, some a frame.
                float ribs = step(0.9, tone) * step(0.5, fract(p.x * 8.0)) * (1.0 - smoothstep(0.03, 0.1, aaP));
                float frame = step(0.55, tone) * step(tone, 0.72) * smoothstep(0.1, 0.1 + aaP, min(toJoint.x, toJoint.y)) * (1.0 - smoothstep(0.13, 0.13 + aaP, min(toJoint.x, toJoint.y)));
                plate *= 1.0 - joint * 0.22 - ribs * 0.12 - frame * 0.14;
                plate *= 1.0 + (fine.g - 0.5) * 0.12;
                highp vec2 lane = abs(fract(p / vec2(6.0, 5.0)) - 0.5) * vec2(6.0, 5.0);
                float toLane = min(lane.x, lane.y);
                float channel = 1.0 - smoothstep(0.15, 0.15 + aaP, toLane);
                plate = mix(plate, materialParams.road.rgb * 1.25, channel * 0.85);
                plate = mix(plate, materialParams.grassLight.rgb * 1.35, (1.0 - smoothstep(0.02, 0.02 + aaP, abs(toLane - 0.17))) * 0.6);
                plate = mix(plate, materialParams.forest.rgb, outside * 0.45);
                highp float along = lane.x < lane.y ? p.y : p.x;
                float run = fract(along * 0.11 - t * 0.16 + fract(sin(dot(floor(p / vec2(6.0, 5.0)), vec2(7.1, 3.3))) * 91.7));
                float circuit = (1.0 - smoothstep(0.022, 0.022 + aaP, toLane)) * (0.22 + 1.2 * smoothstep(0.7, 1.0, run));
                plate = mix(plate, materialParams.glow.rgb, min(circuit, 1.0) * 0.75);
                grass = mix(grass, plate, tech);
                // Sunlit rim right above the bank.
                float rim = smoothstep(-0.14, -0.01, inside) * (1.0 - sunk);
                grass = mix(grass, materialParams.grassLight.rgb * 1.12, rim * mix(0.15, 0.55, farSide));

                // Packed dirt: worn lighter toward the middle, brushed and pebbled.
                float worn = smoothstep(0.08, 0.42, roadIn + (mid.g - 0.5) * 0.35);
                vec3 dirt = mix(materialParams.road.rgb, materialParams.roadLight.rgb, worn);
                dirt *= 1.0 + (fine.g - 0.5) * 0.45;
                dirt *= 1.0 - smoothstep(0.52, 0.72, 1.0 - broad.g) * 0.12;
                // Streets: asphalt with painted edges and a dashed line down the middle.
                vec3 street = mix(materialParams.road.rgb, materialParams.roadLight.rgb, 0.35 + 0.5 * (fine.g - 0.5) + 0.4 * broad.g);
                dirt = mix(dirt, street, tech);
                float edgeLine = smoothstep(0.17, 0.17 + aa, roadIn) * (1.0 - smoothstep(0.2, 0.2 + aa, roadIn));
                float guide = smoothstep(0.515, 0.515 + aa, roadIn) * step(0.5, fract((p.x + p.y) * 0.8)) * tech;
                dirt = mix(dirt, vec3(0.8, 0.85, 0.95), edgeLine * 0.45 * tech);
                dirt = mix(dirt, vec3(1.0, 0.8, 0.35), guide * 0.85);
                // Shade cast by the bank, and a softer one hugging the near edge.
                dirt *= 1.0 - (1.0 - smoothstep(bankW, bankW + mix(0.08, 0.26, farSide), roadIn)) * mix(0.16, 0.3, farSide);

                // Ponds: shallow ring, deep center, foam lapping at the shore.
                float flow = materialParams.waterDeep.a;
                highp float tf = t * flow;
                float wa = texture(materialParams_detail, p * 0.09 + vec2(tf * 0.011, tf * 0.007)).g;
                float wb = texture(materialParams_detail, vec2(p.y, p.x) * 0.13 - vec2(tf * 0.009, -tf * 0.012)).g;
                float depth = pondIn - bankW;
                float lap = 0.026 + 0.016 * sin(tf * 1.4 + (wa - 0.5) * 14.0);
                float foam = (1.0 - smoothstep(lap - 0.015, lap + 0.015, depth)) * 0.7;
                float glint = smoothstep(0.6, 0.68, wa * 0.5 + wb * 0.5) * 0.2 * min(flow, 1.0);
                vec3 pond = mix(materialParams.waterShallow.rgb, materialParams.waterDeep.rgb, smoothstep(0.02, 0.65, depth + (wa - 0.5) * 0.3));
                pond = mix(pond, materialParams.foam.rgb, clamp(foam + glint, 0.0, 1.0));

                // Earth bank between the meadow and whatever lies below it.
                float onBank = 1.0 - smoothstep(bankW - aa, bankW + aa, inside);
                vec3 earth = mix(materialParams.bank.rgb, materialParams.bankDark.rgb, smoothstep(0.15, 1.0, inside / bankW));
                earth *= 1.0 + (fine.g - 0.5) * 1.1 * (1.0 - tech);
                vec3 low = mix(mix(dirt, pond, isPond), earth, onBank);
                vec3 col = mix(grass, low, sunk);
                float wetness = sunk * isPond * (1.0 - onBank);

                // Soft shade under trees and rocks (cooler, never black), then drifting cloud shadows.
                col *= mix(vec3(0.42, 0.5, 0.56), vec3(1.0), clamp(m.a, 0.0, 1.0));
                float cloud = texture(materialParams_detail, vec2(p.x * 0.8 + p.y * 0.6, p.y * 0.8 - p.x * 0.6) * 0.016 + bend + vec2(t * 0.0042, t * 0.0024)).g;
                col *= 1.0 - smoothstep(0.5, 0.66, cloud) * materialParams.clouds * 0.3;

                material.normal = normalize(vec3((wa - 0.5) * 0.5 * wetness * flow, (wb - 0.5) * 0.5 * wetness * flow, 1.0));
                prepareMaterial(material);
                material.baseColor = vec4(col, 1.0);
                material.roughness = mix(mix(0.95, 0.42, tech), mix(0.22, 0.7, foam), wetness);
                material.metallic = 0.0;
                material.reflectance = mix(mix(0.15, 0.45, tech), 0.45, wetness);
                // Glowing cracks in the banks and lava pools (Ashen Marches).
                float pulse = 0.7 + 0.3 * sin(t * 1.8 + p.x * 2.7 + p.y * 1.3);
                float cracks = sunk * onBank * smoothstep(0.5, 0.62, fine.g);
                // The last age: light along every kerb and shore, in the seams and down the streets.
                float kerb = smoothstep(bankW - aa, bankW + aa, inside) * (1.0 - smoothstep(bankW + 0.045, bankW + 0.045 + aa * 2.0, inside));
                float neon = kerb * 0.95 + (1.0 - sunk) * circuit * 0.6 + sunk * (1.0 - isPond) * guide * 0.15;
                vec3 glowCol = materialParams.glow.rgb * mix(cracks, neon, tech) * materialParams.glow.a * pulse;
                glowCol += pond * wetness * materialParams.foam.a * (0.8 + 0.2 * pulse);
                material.emissive = vec4(glowCol, 0.0);
            }
            """.trimIndent(),
        )

    /** The land of the realm map, see [RealmGround]. */
    val REALM_GROUND = Shader("realmGround").require(MaterialBuilder.VertexAttribute.COLOR).sampler("lines").sampler("claims").sampler("detail")
        .uniforms(MaterialBuilder.UniformType.FLOAT4, "frame")
        .shading(MaterialBuilder.Shading.LIT)
        .material(
            """
            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                highp vec3 wp = getUserWorldPosition();
                highp vec2 p = wp.xz;
                highp vec2 uv = (p - materialParams.frame.xy) / materialParams.frame.zw;
                highp float t = getUserTime().x;
                vec4 m = texture(materialParams_lines, uv);
                vec3 fine = texture(materialParams_detail, p * 0.27).rgb;
                vec3 mid = texture(materialParams_detail, vec2(p.y, -p.x) * 0.071 + 0.31).rgb;
                float aa = clamp((fwidth(p.x) + fwidth(p.y)) * 0.6, 0.008, 0.16);
                float wob = (mid.g - 0.5) * 0.14 + (fine.g - 0.5) * 0.05;

                // Brushed ground in the colours of its region.
                vec3 col = getColor().rgb;
                col *= 1.0 + (fine.r - 0.5) * 0.85 + (mid.r - 0.5) * 0.55;

                // Roads: packed earth, lighter in the middle, with a darker rim.
                float road = m.r * 1.6 - 0.2 + wob * 0.55;
                float onRoad = 1.0 - smoothstep(-aa, aa, road);
                vec3 dirt = mix(vec3(0.44, 0.27, 0.13), vec3(0.72, 0.52, 0.30), smoothstep(0.0, -0.11, road));
                dirt *= 1.0 + (fine.g - 0.5) * 0.7;
                col *= 1.0 - (1.0 - smoothstep(0.0, 0.10 + aa, road)) * 0.3;
                col = mix(col, mix(dirt, col, 0.18), onRoad);

                // Rivers with sandy banks; light runs down the stream.
                float river = m.g * 1.6 - 0.2 + wob * 0.8;
                col = mix(col, vec3(0.60, 0.46, 0.27), (1.0 - smoothstep(0.02, 0.12 + aa, river)) * 0.75);
                float wet = 1.0 - smoothstep(-aa, aa, river);
                float wa = texture(materialParams_detail, p * 0.19 + vec2(t * 0.012, t * 0.016)).g;
                float wb = texture(materialParams_detail, vec2(p.y, p.x) * 0.27 - vec2(t * 0.014, -t * 0.010)).g;
                vec3 stream = mix(vec3(0.20, 0.55, 0.66), vec3(0.05, 0.27, 0.46), smoothstep(-0.01, -0.16, river + (wa - 0.5) * 0.06));
                stream = mix(stream, vec3(0.85, 0.95, 0.97), smoothstep(0.56, 0.64, wa * 0.5 + wb * 0.5) * 0.4 + (1.0 - smoothstep(0.0, 0.035, -river)) * 0.35);
                col = mix(col, stream, wet);

                // Whose land it is: a line along the border and a glow that fades inward.
                vec4 claim = texture(materialParams_claims, uv);
                float inside = (claim.a * 2.0 - 1.0) * 3.0 + wob * 0.6;
                float mine = smoothstep(-aa, aa, inside);
                float edge = mine * (1.0 - smoothstep(0.11, 0.11 + aa, inside));
                col = mix(col, claim.rgb, mine * (0.04 + 0.34 * exp(-max(inside, 0.0) * 1.9)) * (1.0 - wet * 0.6));
                col = mix(col, claim.rgb * 1.1 + 0.04, edge * 0.92);
                col *= 1.0 - (smoothstep(-0.1 - aa, -0.02, inside) * (1.0 - mine)) * 0.32 * step(0.004, claim.a);

                // Wet sand at the water's edge, soft shade under woods and houses, drifting clouds.
                col *= mix(0.72, 1.0, smoothstep(0.0, 0.07, wp.y + 0.2));
                col *= mix(vec3(0.40, 0.48, 0.55), vec3(1.0), m.a);
                vec2 bend = (mid.gr - 0.5) * 0.05;
                float cloud = texture(materialParams_detail, vec2(p.x * 0.8 + p.y * 0.6, p.y * 0.8 - p.x * 0.6) * 0.0125 + bend + vec2(t * 0.0032, t * 0.0019)).g;
                col *= 1.0 - smoothstep(0.52, 0.64, cloud) * 0.24;

                material.baseColor = vec4(col, 1.0);
                material.roughness = mix(0.95, 0.3, wet);
                material.metallic = 0.0;
                material.reflectance = mix(0.15, 0.4, wet);
                material.emissive = vec4(claim.rgb * edge * 0.10, 0.0);
            }
            """.trimIndent(),
        )

    /** The sea of the realm map. */
    val REALM_SEA = Shader("realmSea").sampler("lines").sampler("detail")
        .uniforms(MaterialBuilder.UniformType.FLOAT4, "frame")
        .shading(MaterialBuilder.Shading.LIT)
        .material(
            """
            void material(inout MaterialInputs material) {
                highp vec2 p = getUserWorldPosition().xz;
                highp float t = getUserTime().x;
                float floorY = texture(materialParams_lines, (p - materialParams.frame.xy) / materialParams.frame.zw).b * 1.6 - 0.8;
                float deep = -0.2 - floorY;
                float wa = texture(materialParams_detail, p * 0.083 + vec2(t * 0.006, t * 0.004)).g;
                float wb = texture(materialParams_detail, vec2(p.y, p.x) * 0.121 - vec2(t * 0.005, -t * 0.007)).g;
                float broad = texture(materialParams_detail, vec2(p.x + p.y, p.y - p.x) * 0.013 + vec2(t * 0.0006)).g;

                vec3 col = mix(vec3(0.24, 0.66, 0.66), vec3(0.06, 0.34, 0.52), smoothstep(0.0, 0.34, deep + (wa - 0.5) * 0.16));
                col = mix(col, vec3(0.025, 0.17, 0.36), smoothstep(0.24, 0.6, deep + (broad - 0.5) * 0.3));
                // Foam laps at the shore, and rings of it roll in over the shallows.
                float lap = 0.030 + 0.016 * sin(t * 1.1 + (wa - 0.5) * 16.0);
                float foam = (1.0 - smoothstep(lap, lap + 0.02, deep)) * 0.9;
                float ring = fract(deep * 4.6 + t * 0.07 + (wb - 0.5) * 0.35);
                float roll = smoothstep(0.84, 0.93, ring) * (1.0 - smoothstep(0.95, 1.0, ring));
                foam += roll * (1.0 - smoothstep(0.1, 0.42, deep)) * smoothstep(0.4, 0.56, wa) * 0.75;
                float glint = smoothstep(0.585, 0.65, wa * 0.5 + wb * 0.5) * 0.16;
                col = mix(col, vec3(0.90, 0.97, 0.98), clamp(foam + glint, 0.0, 1.0));
                float cloud = texture(materialParams_detail, vec2(p.x * 0.8 + p.y * 0.6, p.y * 0.8 - p.x * 0.6) * 0.0125 + vec2(t * 0.0032, t * 0.0019)).g;
                col *= 1.0 - smoothstep(0.52, 0.64, cloud) * 0.2;

                material.normal = normalize(vec3((wa - 0.5) * 0.5, (wb - 0.5) * 0.5, 1.0));
                prepareMaterial(material);
                material.baseColor = vec4(col, 1.0);
                material.roughness = mix(0.26, 0.7, clamp(foam, 0.0, 1.0));
                material.metallic = 0.0;
                material.reflectance = 0.45;
            }
            """.trimIndent(),
        )

    /** The clouds over unknown land, see [RealmMist]. */
    val REALM_MIST = Shader("realmMist")
        .samplerParameter(
            MaterialBuilder.SamplerType.SAMPLER_2D, MaterialBuilder.SamplerFormat.FLOAT,
            MaterialBuilder.ParameterPrecision.MEDIUM, "visibility",
        )
        .uniformParameter(MaterialBuilder.UniformType.FLOAT2, "extent")
        .uniformParameter(MaterialBuilder.UniformType.FLOAT, "reveal")
        .shading(MaterialBuilder.Shading.UNLIT)
        .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
        .depthWrite(false)
        .material(
            """
            float mistHash(vec2 p) {
                vec3 q = fract(vec3(p.xyx) * 0.1031);
                q += dot(q, q.yzx + 33.33);
                return fract((q.x + q.y) * q.z);
            }

            float mistNoise(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                vec2 w = f * f * (3.0 - 2.0 * f);
                float a = mix(mistHash(i), mistHash(i + vec2(1.0, 0.0)), w.x);
                float b = mix(mistHash(i + vec2(0.0, 1.0)), mistHash(i + 1.0), w.x);
                return mix(a, b, w.y);
            }

            void material(inout MaterialInputs material) {
                prepareMaterial(material);
                highp vec2 p = getUserWorldPosition().xz;
                vec2 limits = materialParams.extent;
                vec2 mask = texture(materialParams_visibility, p / limits).rg;
                float cover = mix(mask.x, mask.y, materialParams.reveal);
                highp float t = getUserTime().x;
                vec2 drift = vec2(0.22, -0.15) * t;
                float broad = mistNoise((p + drift) * vec2(0.12, 0.17));
                float wisps = mistNoise((p - drift * 0.6) * vec2(0.32, 0.43));
                float cloud = mix(broad, wisps, 0.32);
                float distOutside = max(max(-p.x, p.x - limits.x), max(-p.y, p.y - limits.y));
                // The open sea has no secrets: only the coast lies in the mist.
                float border = 1.0 - smoothstep(1.0, 7.0, distOutside + (cloud - 0.5) * 5.0);
                float feathered = cover + (cloud - 0.5) * 0.55 * cover * (1.0 - cover);
                float alpha = smoothstep(0.06, 0.96, feathered) * mix(0.85, 0.97, cloud) * border;
                vec3 cloudColor = mix(vec3(0.25, 0.36, 0.48), vec3(0.70, 0.82, 0.87), smoothstep(0.12, 0.89, cloud));
                material.baseColor = vec4(cloudColor * alpha, alpha);
            }
            """.trimIndent(),
        )

    val all = listOf(
        LIT, METAL, CRYSTAL, GLOW, GHOST, WATER, NEON, FOLIAGE, CLOTH, DECAL, VAPOR, MARKER,
        PAINTED_GROUND, REALM_GROUND, REALM_SEA, REALM_MIST,
    )
}
