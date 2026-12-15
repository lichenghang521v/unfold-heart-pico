package com.unfold.heart.data

import android.content.Context
import org.json.JSONObject

/** 一个零件的描述，来自 assets/heart/parts.json（格式见 docs/产品设计.md 8.2）。 */
data class Part(
    val id: String,
    /** GLB 里的节点名 */
    val node: String,
    val nameZh: String,
    val nameEn: String,
    val group: String,
    val summaryZh: String?,
    /** 包围盒（米，模型坐标），null 表示 parts.json 里没写 */
    val boundsMin: FloatArray?,
    val boundsMax: FloatArray?,
    /** 跳动分组："atrium" / "ventricle"，null 表示不跳（瓣膜、大血管） */
    val beat: String?,
    /** 这个零件发出的心音："s1" / "s2"，null 表示不发声 */
    val sound: String?,
    /** 拆解档位 → 相对原位置的偏移（米，模型坐标）；0 档（整体）不写，即不动 */
    val explode: Map<Int, FloatArray>,
    /** 拆开后是否显示名字标签 */
    val label: Boolean,
) {
    /** 某一档的偏移；这一档没写时沿用更低一档 */
    fun explodeOffset(level: Int): FloatArray =
        (level downTo 1).firstNotNullOfOrNull { explode[it] } ?: ZERO

    /** 包围盒中心；没有包围盒时为 null */
    val center: FloatArray?
        get() {
            val lo = boundsMin ?: return null
            val hi = boundsMax ?: return null
            return FloatArray(3) { (lo[it] + hi[it]) / 2f }
        }

    private companion object {
        val ZERO = FloatArray(3)
    }
}

/** 心跳配置，来自 parts.json 的 beat 字段 */
data class BeatConfig(
    val bpm: Float,
    /** 心音 id（s1/s2）→ 相对 assets/ 的音频路径 */
    val sounds: Map<String, String>,
)

data class PartsCatalog(
    /** 相对 assets/ 的模型路径 */
    val modelFile: String,
    /** 模型包围盒中心（米），用来把心脏摆到窗口中央 */
    val modelCenter: FloatArray,
    val attribution: String,
    val beat: BeatConfig,
    val parts: List<Part>,
) {
    private val byNode = parts.associateBy { it.node }
    private val byId = parts.associateBy { it.id }

    fun partForNode(node: String): Part? = byNode[node]

    fun partById(id: String): Part? = byId[id]

    companion object {
        const val ASSET_PATH = "heart/parts.json"

        fun load(context: Context, path: String = ASSET_PATH): PartsCatalog {
            val text = context.assets.open(path).bufferedReader().use { it.readText() }
            return parse(text)
        }

        fun parse(text: String): PartsCatalog {
            val root = JSONObject(text)
            val model = root.getJSONObject("model")
            val center = model.optJSONArray("center")
            val parts = root.getJSONArray("parts")
            val beat = root.optJSONObject("beat")
            val sounds = beat?.optJSONObject("sounds")
            return PartsCatalog(
                modelFile = model.getString("file"),
                modelCenter =
                    FloatArray(3) { i -> center?.optDouble(i, 0.0)?.toFloat() ?: 0f },
                attribution = model.optString("attribution"),
                beat =
                    BeatConfig(
                        bpm = beat?.optDouble("bpm", 75.0)?.toFloat() ?: 75f,
                        sounds =
                            sounds?.keys()?.asSequence()?.associateWith { sounds.getString(it) }
                                ?: emptyMap(),
                    ),
                parts =
                    List(parts.length()) { i ->
                        val p = parts.getJSONObject(i)
                        val name = p.getJSONObject("name")
                        Part(
                            id = p.getString("id"),
                            node = p.getString("node"),
                            nameZh = name.getString("zh"),
                            nameEn = name.optString("en"),
                            group = p.optString("group"),
                            summaryZh = p.optJSONObject("summary")?.optString("zh"),
                            boundsMin = p.optJSONObject("bounds")?.floats("min"),
                            boundsMax = p.optJSONObject("bounds")?.floats("max"),
                            beat = p.optString("beat").ifEmpty { null },
                            sound = p.optString("sound").ifEmpty { null },
                            explode =
                                p.optJSONObject("explode")?.let { e ->
                                    e.keys().asSequence().associate { it.toInt() to e.floats(it)!! }
                                } ?: emptyMap(),
                            label = p.optBoolean("label", true),
                        )
                    },
            )
        }
    }
}

private fun JSONObject.floats(key: String): FloatArray? {
    val a = optJSONArray(key) ?: return null
    return FloatArray(a.length()) { a.getDouble(it).toFloat() }
}
