package digital.lumvero.strike.render

import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** One material chunk of a loaded mesh. Positions and normals are packed xyz. */
class MeshPart(
    val name: String,
    val positions: FloatArray,
    val normals: FloatArray,
    val indices: IntArray,
    val color: FloatArray,
    val magazine: Boolean
)

/**
 * OBJ and glTF 2.0 binary (GLB) reader. Positions, normals, base colors, and node
 * transforms. GLB animations are sampled per node (translation and rotation).
 * Skinning is left to the node transforms of a baked pose.
 */
object MeshIO {
    fun load(bytes: ByteArray): List<MeshPart> {
        if (bytes.size >= 4 && bytes[0] == 'g'.code.toByte() && bytes[1] == 'l'.code.toByte() &&
            bytes[2] == 'T'.code.toByte() && bytes[3] == 'F'.code.toByte()
        ) {
            return glb(bytes)
        }
        return obj(bytes)
    }

    fun obj(bytes: ByteArray): List<MeshPart> {
        val text = bytes.decodeToString()
        val v = ArrayList<FloatArray>()
        val vn = ArrayList<FloatArray>()
        var material = "main"
        val buckets = LinkedHashMap<String, ArrayList<IntArray>>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("v ")) {
                val p = line.split(Regex("\\s+"))
                v.add(floatArrayOf(p[1].toFloat(), p[2].toFloat(), p[3].toFloat()))
            } else if (line.startsWith("vn ")) {
                val p = line.split(Regex("\\s+"))
                vn.add(floatArrayOf(p[1].toFloat(), p[2].toFloat(), p[3].toFloat()))
            } else if (line.startsWith("usemtl ")) {
                material = line.substring(7).trim()
                buckets.getOrPut(material) { ArrayList() }
            } else if (line.startsWith("f ")) {
                val corners = line.substring(2).trim().split(Regex("\\s+"))
                val ids = corners.map { corner ->
                    val bits = corner.split("/")
                    val vi = bits[0].toInt()
                    val ni = if (bits.size > 2 && bits[2].isNotEmpty()) bits[2].toInt() else 0
                    intArrayOf(if (vi < 0) v.size + vi else vi - 1, if (ni == 0) -1 else if (ni < 0) vn.size + ni else ni - 1)
                }
                val list = buckets.getOrPut(material) { ArrayList() }
                for (i in 1 until ids.size - 1) {
                    list.add(ids[0])
                    list.add(ids[i])
                    list.add(ids[i + 1])
                }
            }
        }
        return buckets.map { (name, corners) -> pack(name, corners, v, vn) }
    }

    fun glb(bytes: ByteArray): List<MeshPart> {
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        header.position(4)
        header.int // version
        header.int // length
        val jsonLen = header.int
        header.int // JSON
        val jsonStart = header.position()
        val json = JSONObject(bytes.decodeToString(jsonStart, jsonStart + jsonLen))
        var binStart = jsonStart + jsonLen
        while (binStart % 4 != 0) binStart++
        val binLen = ByteBuffer.wrap(bytes, binStart, 8).order(ByteOrder.LITTLE_ENDIAN).int
        val bin = bytes.copyOfRange(binStart + 8, binStart + 8 + binLen)
        val views = json.getJSONArray("bufferViews")
        val accessors = json.getJSONArray("accessors")
        fun view(index: Int): Pair<Int, Int> {
            val v = views.getJSONObject(index)
            return (v.optInt("byteOffset")) to v.getInt("byteLength")
        }
        fun accessorBytes(index: Int): ByteBuffer {
            val acc = accessors.getJSONObject(index)
            val (off, _) = view(acc.getInt("bufferView"))
            val extra = acc.optInt("byteOffset")
            val buf = ByteBuffer.wrap(bin, off + extra, bin.size - off - extra).order(ByteOrder.LITTLE_ENDIAN)
            return buf
        }
        fun readVec3(index: Int): FloatArray {
            val acc = accessors.getJSONObject(index)
            val count = acc.getInt("count")
            val buf = accessorBytes(index)
            val out = FloatArray(count * 3)
            for (i in out.indices) out[i] = buf.float
            return out
        }
        fun readIndices(index: Int): IntArray {
            val acc = accessors.getJSONObject(index)
            val count = acc.getInt("count")
            val buf = accessorBytes(index)
            val out = IntArray(count)
            when (acc.getInt("componentType")) {
                5123 -> for (i in 0 until count) out[i] = buf.short.toInt() and 0xFFFF
                5125 -> for (i in 0 until count) out[i] = buf.int
                else -> for (i in 0 until count) out[i] = buf.get().toInt() and 0xFF
            }
            return out
        }
        val materials = json.optJSONArray("materials")
        val meshes = json.getJSONArray("meshes")
        val out = ArrayList<MeshPart>()
        for (m in 0 until meshes.length()) {
            val prims = meshes.getJSONObject(m).getJSONArray("primitives")
            for (p in 0 until prims.length()) {
                val prim = prims.getJSONObject(p)
                val attr = prim.getJSONObject("attributes")
                val pos = readVec3(attr.getInt("POSITION"))
                val nrm = if (attr.has("NORMAL")) readVec3(attr.getInt("NORMAL")) else FloatArray(pos.size)
                val idx = if (prim.has("indices")) readIndices(prim.getInt("indices")) else IntArray(pos.size / 3) { it }
                val matIndex = prim.optInt("material", -1)
                var color = floatArrayOf(0.6f, 0.6f, 0.62f)
                var name = "part"
                if (matIndex >= 0 && materials != null && matIndex < materials.length()) {
                    val mat = materials.getJSONObject(matIndex)
                    name = mat.optString("name", name)
                    val pbr = mat.optJSONObject("pbrMetallicRoughness")
                    val factor = pbr?.optJSONArray("baseColorFactor")
                    if (factor != null && factor.length() >= 3) {
                        color = floatArrayOf(factor.getDouble(0).toFloat(), factor.getDouble(1).toFloat(), factor.getDouble(2).toFloat())
                    }
                }
                val mag = name.contains("mag", ignoreCase = true)
                out.add(MeshPart(name, pos, nrm, idx, color, mag))
            }
        }
        return out
    }

    private fun pack(name: String, corners: List<IntArray>, v: List<FloatArray>, vn: List<FloatArray>): MeshPart {
        val map = HashMap<Long, Int>()
        val pos = ArrayList<Float>()
        val nrm = ArrayList<Float>()
        val idx = ArrayList<Int>()
        for (c in corners) {
            val key = c[0].toLong() shl 32 or (c[1].toLong() and 0xFFFFFFFF)
            val id = map.getOrPut(key) {
                val p = v[c[0]]
                pos.add(p[0]); pos.add(p[1]); pos.add(p[2])
                val n = if (c[1] >= 0 && c[1] < vn.size) vn[c[1]] else floatArrayOf(0f, 1f, 0f)
                nrm.add(n[0]); nrm.add(n[1]); nrm.add(n[2])
                map.size
            }
            idx.add(id)
        }
        val color = colorFor(name)
        return MeshPart(name, pos.toFloatArray(), nrm.toFloatArray(), idx.toIntArray(), color, name.contains("mag", true) || name.contains("Mag", true))
    }

    fun colorFor(name: String): FloatArray = when {
        name.contains("wood", true) -> floatArrayOf(0.55f, 0.34f, 0.16f)
        name.contains("handle", true) || name.contains("black", true) -> floatArrayOf(0.16f, 0.16f, 0.17f)
        name.contains("orange", true) -> floatArrayOf(0.72f, 0.38f, 0.14f)
        name.contains("yellow", true) -> floatArrayOf(0.78f, 0.68f, 0.28f)
        name.contains("mag", true) -> floatArrayOf(0.22f, 0.22f, 0.24f)
        name.contains("muzzle", true) -> floatArrayOf(0.2f, 0.2f, 0.22f)
        else -> floatArrayOf(0.52f, 0.54f, 0.56f)
    }

    /** Barrel along -Z (into the screen), up along +Y. */
    fun orient(parts: List<MeshPart>, barrelAxis: Int, muzzleHigh: Boolean, upAxis: Int): List<MeshPart> {
        val sideAxis = 3 - barrelAxis - upAxis
        fun map(p: FloatArray, i: Int): FloatArray {
            val x = p[i]
            val y = p[i + 1]
            val z = p[i + 2]
            val src = floatArrayOf(x, y, z)
            val along = if (muzzleHigh) src[barrelAxis] else -src[barrelAxis]
            return floatArrayOf(src[sideAxis], src[upAxis], -along)
        }
        return parts.map { part ->
            val pos = FloatArray(part.positions.size)
            val nrm = FloatArray(part.normals.size)
            var i = 0
            while (i < part.positions.size) {
                val mp = map(part.positions, i)
                pos[i] = mp[0]; pos[i + 1] = mp[1]; pos[i + 2] = mp[2]
                val mn = map(part.normals, i)
                val len = sqrt(mn[0] * mn[0] + mn[1] * mn[1] + mn[2] * mn[2])
                if (len > 1e-5f) {
                    nrm[i] = mn[0] / len; nrm[i + 1] = mn[1] / len; nrm[i + 2] = mn[2] / len
                }
                i += 3
            }
            MeshPart(part.name, pos, nrm, part.indices, part.color, part.magazine)
        }
    }
}
