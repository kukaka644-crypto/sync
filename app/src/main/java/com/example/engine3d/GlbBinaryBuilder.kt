package com.example.engine3d

import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Material definition for packaging textured & PBR geometry into standard glTF 2.0 (.glb) buffers
 * loaded via Google Filament's gltfio AssetLoader.
 */
data class GlbMaterialSpec(
    val name: String,
    val baseColorFactor: FloatArray = floatArrayOf(1f, 1f, 1f, 1f),
    val metallicFactor: Float = 0.08f,
    val roughnessFactor: Float = 0.65f,
    val emissiveFactor: FloatArray = floatArrayOf(0f, 0f, 0f),
    val alphaMode: String = "OPAQUE",
    val doubleSided: Boolean = false,
    val unlit: Boolean = false,
    val textureBitmap: Bitmap? = null,
    val repeatTexture: Boolean = true
)

data class GlbPrimitiveSpec(
    val mesh: GlMesh,
    val materialIndex: Int,
    val useVertexColor: Boolean = true
)

/**
 * Generates self-contained glTF 2.0 binary (.glb) ByteBuffers in memory with embedded PNG textures,
 * linear vertex colors, PBR factors, and exact bounding boxes for Filament gltfio.
 */
object GlbBinaryBuilder {

    fun buildGlb(
        materials: List<GlbMaterialSpec>,
        primitives: List<GlbPrimitiveSpec>,
        nodeName: String = "stage_root"
    ): ByteBuffer {
        val binStream = ByteArrayOutputStream(64 * 1024)
        val bufferViews = JSONArray()
        val accessors = JSONArray()
        val images = JSONArray()
        val textures = JSONArray()
        val samplers = JSONArray()
        val gltfMaterials = JSONArray()

        var repeatSamplerIdx = -1
        var clampSamplerIdx = -1
        val matTexIndex = IntArray(materials.size) { -1 }

        // 1. Pack embedded PNG textures
        for ((idx, mat) in materials.withIndex()) {
            val bmp = mat.textureBitmap ?: continue
            val pngBytes = ByteArrayOutputStream().apply {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, this)
            }.toByteArray()

            padTo4(binStream)
            val byteOffset = binStream.size()
            binStream.write(pngBytes)

            val bvIndex = bufferViews.length()
            bufferViews.put(
                JSONObject()
                    .put("buffer", 0)
                    .put("byteOffset", byteOffset)
                    .put("byteLength", pngBytes.size)
            )

            val imgIndex = images.length()
            images.put(
                JSONObject()
                    .put("bufferView", bvIndex)
                    .put("mimeType", "image/png")
            )

            val samplerIdx = if (mat.repeatTexture) {
                if (repeatSamplerIdx < 0) {
                    repeatSamplerIdx = samplers.length()
                    samplers.put(
                        JSONObject()
                            .put("magFilter", 9729)
                            .put("minFilter", 9987)
                            .put("wrapS", 10497)
                            .put("wrapT", 10497)
                    )
                }
                repeatSamplerIdx
            } else {
                if (clampSamplerIdx < 0) {
                    clampSamplerIdx = samplers.length()
                    samplers.put(
                        JSONObject()
                            .put("magFilter", 9729)
                            .put("minFilter", 9987)
                            .put("wrapS", 33071)
                            .put("wrapT", 33071)
                    )
                }
                clampSamplerIdx
            }

            val texIdx = textures.length()
            textures.put(
                JSONObject()
                    .put("sampler", samplerIdx)
                    .put("source", imgIndex)
            )
            matTexIndex[idx] = texIdx
        }

        // 2. Pack materials
        var usesUnlitExtension = false
        for ((idx, mat) in materials.withIndex()) {
            val pbr = JSONObject()
                .put("baseColorFactor", JSONArray(mat.baseColorFactor.map { it.toDouble() }))
                .put("metallicFactor", mat.metallicFactor.toDouble())
                .put("roughnessFactor", mat.roughnessFactor.toDouble())
            if (matTexIndex[idx] >= 0) {
                pbr.put("baseColorTexture", JSONObject().put("index", matTexIndex[idx]))
            }
            val matJson = JSONObject()
                .put("name", mat.name)
                .put("pbrMetallicRoughness", pbr)
                .put("doubleSided", mat.doubleSided)

            if (mat.emissiveFactor.any { it > 0.001f }) {
                matJson.put("emissiveFactor", JSONArray(mat.emissiveFactor.map { it.toDouble() }))
            }
            if (mat.alphaMode != "OPAQUE") {
                matJson.put("alphaMode", mat.alphaMode)
            }
            if (mat.unlit) {
                usesUnlitExtension = true
                matJson.put("extensions", JSONObject().put("KHR_materials_unlit", JSONObject()))
            }
            gltfMaterials.put(matJson)
        }

        // 3. Pack geometry primitives from interleaved [x,y,z, nx,ny,nz, u,v, r,g,b] FloatBuffers
        val gltfPrimitives = JSONArray()
        for (prim in primitives) {
            val vCount = prim.mesh.vertexCount
            if (vCount <= 0) continue

            val strideFloats = 11
            val posBytes = ByteBuffer.allocate(vCount * 12).order(ByteOrder.LITTLE_ENDIAN)
            val normBytes = ByteBuffer.allocate(vCount * 12).order(ByteOrder.LITTLE_ENDIAN)
            val uvBytes = ByteBuffer.allocate(vCount * 8).order(ByteOrder.LITTLE_ENDIAN)
            val colBytes = if (prim.useVertexColor) ByteBuffer.allocate(vCount * 12).order(ByteOrder.LITTLE_ENDIAN) else null
            val idxBytes = ByteBuffer.allocate(vCount * 4).order(ByteOrder.LITTLE_ENDIAN)

            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var minZ = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY

            val fb = prim.mesh.buffer
            fb.position(0)
            val row = FloatArray(strideFloats)
            for (i in 0 until vCount) {
                fb.get(row, 0, strideFloats)
                val x = row[0]
                val y = row[1]
                val z = row[2]
                minX = min(minX, x); minY = min(minY, y); minZ = min(minZ, z)
                maxX = max(maxX, x); maxY = max(maxY, y); maxZ = max(maxZ, z)

                posBytes.putFloat(x).putFloat(y).putFloat(z)
                normBytes.putFloat(row[3]).putFloat(row[4]).putFloat(row[5])
                uvBytes.putFloat(row[6]).putFloat(row[7])
                colBytes?.putFloat(srgbToLinear(row[8]))
                    ?.putFloat(srgbToLinear(row[9]))
                    ?.putFloat(srgbToLinear(row[10]))
                idxBytes.putInt(i)
            }
            fb.position(0)

            val posAcc = appendAccessor(
                binStream, bufferViews, accessors,
                posBytes.array(), 34962, vCount, 5126, "VEC3",
                minArray = floatArrayOf(minX, minY, minZ),
                maxArray = floatArrayOf(maxX, maxY, maxZ)
            )
            val normAcc = appendAccessor(
                binStream, bufferViews, accessors,
                normBytes.array(), 34962, vCount, 5126, "VEC3"
            )
            val uvAcc = appendAccessor(
                binStream, bufferViews, accessors,
                uvBytes.array(), 34962, vCount, 5126, "VEC2"
            )
            val colAcc = colBytes?.let {
                appendAccessor(
                    binStream, bufferViews, accessors,
                    it.array(), 34962, vCount, 5126, "VEC3"
                )
            }
            val idxAcc = appendAccessor(
                binStream, bufferViews, accessors,
                idxBytes.array(), 34963, vCount, 5125, "SCALAR"
            )

            val attrs = JSONObject()
                .put("POSITION", posAcc)
                .put("NORMAL", normAcc)
                .put("TEXCOORD_0", uvAcc)
            if (colAcc != null) {
                attrs.put("COLOR_0", colAcc)
            }

            gltfPrimitives.put(
                JSONObject()
                    .put("attributes", attrs)
                    .put("indices", idxAcc)
                    .put("material", prim.materialIndex)
                    .put("mode", 4)
            )
        }

        padTo4(binStream)
        val binArray = binStream.toByteArray()

        val root = JSONObject()
            .put("asset", JSONObject().put("version", "2.0").put("generator", "ApexDriveGLB"))
            .put("scene", 0)
            .put("scenes", JSONArray().put(JSONObject().put("nodes", JSONArray().put(0))))
            .put("nodes", JSONArray().put(JSONObject().put("name", nodeName).put("mesh", 0)))
            .put("meshes", JSONArray().put(JSONObject().put("name", nodeName).put("primitives", gltfPrimitives)))
            .put("materials", gltfMaterials)
            .put("accessors", accessors)
            .put("bufferViews", bufferViews)
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", binArray.size)))

        if (textures.length() > 0) {
            root.put("images", images)
                .put("textures", textures)
                .put("samplers", samplers)
        }
        if (usesUnlitExtension) {
            root.put("extensionsUsed", JSONArray().put("KHR_materials_unlit"))
        }

        // org.json escapes "/" as "\/"; Filament gltfio expects literal "image/png"
        val jsonRaw = root.toString().replace("\\/", "/").toByteArray(StandardCharsets.UTF_8)
        val jsonPad = (4 - (jsonRaw.size % 4)) % 4
        val jsonChunkLen = jsonRaw.size + jsonPad
        val totalLen = 12 + 8 + jsonChunkLen + 8 + binArray.size

        val glb = ByteBuffer.allocateDirect(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        // GLB Header
        glb.putInt(0x46546C67) // "glTF"
        glb.putInt(2)
        glb.putInt(totalLen)
        // JSON Chunk
        glb.putInt(jsonChunkLen)
        glb.putInt(0x4E4F534A) // "JSON"
        glb.put(jsonRaw)
        repeat(jsonPad) { glb.put(0x20.toByte()) }
        // BIN Chunk
        glb.putInt(binArray.size)
        glb.putInt(0x004E4942) // "BIN\0"
        glb.put(binArray)
        glb.flip()
        return glb
    }

    private fun appendAccessor(
        bin: ByteArrayOutputStream,
        bufferViews: JSONArray,
        accessors: JSONArray,
        data: ByteArray,
        target: Int,
        count: Int,
        componentType: Int,
        type: String,
        minArray: FloatArray? = null,
        maxArray: FloatArray? = null
    ): Int {
        padTo4(bin)
        val offset = bin.size()
        bin.write(data)

        val bvIdx = bufferViews.length()
        bufferViews.put(
            JSONObject()
                .put("buffer", 0)
                .put("byteOffset", offset)
                .put("byteLength", data.size)
                .put("target", target)
        )

        val accIdx = accessors.length()
        val acc = JSONObject()
            .put("bufferView", bvIdx)
            .put("componentType", componentType)
            .put("count", count)
            .put("type", type)
        if (minArray != null && maxArray != null) {
            acc.put("min", JSONArray(minArray.map { it.toDouble() }))
            acc.put("max", JSONArray(maxArray.map { it.toDouble() }))
        }
        accessors.put(acc)
        return accIdx
    }

    private fun padTo4(stream: ByteArrayOutputStream) {
        val rem = stream.size() % 4
        if (rem != 0) {
            repeat(4 - rem) { stream.write(0) }
        }
    }

    fun srgbToLinear(c: Float): Float =
        c.coerceIn(0f, 1f).toDouble().pow(2.2).toFloat()
}
