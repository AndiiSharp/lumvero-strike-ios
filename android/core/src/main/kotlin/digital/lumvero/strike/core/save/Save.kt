package digital.lumvero.strike.core.save

import digital.lumvero.strike.core.weapons.AttachmentId
import digital.lumvero.strike.core.weapons.CamoId
import digital.lumvero.strike.core.weapons.PaletteId
import digital.lumvero.strike.core.weapons.Tuning
import digital.lumvero.strike.core.weapons.WeaponId

/** Spec 14 and 17. Versioned profile JSON. The Android store keeps the blob. */
data class SettingsSnapshot(
    val curve: String,
    val fov: Int,
    val gyro: Boolean,
    val aimAssist: Int,
    val haptics: Boolean,
    val palette: String,
    val reducedMotion: Boolean,
    val subtitles: Boolean,
    val leftHand: Boolean,
    val tier: Int = 2,
    val graphics: String = "high"
) {
    companion object {
        val standard = SettingsSnapshot(
            curve = "mild",
            fov = Tuning.fovDefault,
            gyro = false,
            aimAssist = 0,
            haptics = true,
            palette = PaletteId.STANDARD.raw,
            reducedMotion = false,
            subtitles = true,
            leftHand = false,
            tier = 2,
            graphics = "high"
        )
    }
}

data class LoadoutPreset(
    val primary: String,
    val camo: String,
    val left: String,
    val right: String
) {
    companion object {
        val standard = LoadoutPreset(
            primary = WeaponId.LEISTE.raw,
            camo = CamoId.BONE.raw,
            left = AttachmentId.DAEMPFER.raw,
            right = AttachmentId.STUETZE.raw
        )
    }
}

data class ProfileSnapshot(
    val schemaVersion: Int,
    val seed: ULong,
    val xp: Int,
    val kills: Int,
    val deaths: Int,
    val plants: Int,
    val defuses: Int,
    val wins: Int,
    val weaponXp: Map<String, Int>,
    val presets: List<LoadoutPreset>,
    val settings: SettingsSnapshot,
    val tutorialDone: Boolean
) {
    companion object {
        fun fresh(seed: ULong) = ProfileSnapshot(
            schemaVersion = SaveMigration.current,
            seed = seed,
            xp = 0,
            kills = 0,
            deaths = 0,
            plants = 0,
            defuses = 0,
            wins = 0,
            weaponXp = emptyMap(),
            presets = listOf(LoadoutPreset.standard, LoadoutPreset.standard, LoadoutPreset.standard),
            settings = SettingsSnapshot.standard,
            tutorialDone = false
        )
    }
}

sealed class SaveException(message: String) : Exception(message) {
    data object Corrupt : SaveException("corrupt")
    class UnknownVersion(val version: Int) : SaveException("unknown")
}

object SaveMigration {
    const val current = 1

    fun migrate(data: ByteArray, injectedSeed: ULong): ProfileSnapshot {
        val raw = Json.parse(data.toString(Charsets.UTF_8))
        val obj = raw as? Json.Obj ?: throw SaveException.Corrupt
        val version = obj.int("schemaVersion") ?: 0
        if (version > current) throw SaveException.UnknownVersion(version)
        if (version == current) return decode(obj)
        var fresh = ProfileSnapshot.fresh(injectedSeed)
        obj.int("xp")?.let { fresh = fresh.copy(xp = it) }
        obj.ulong("seed")?.let { fresh = fresh.copy(seed = it) }
        return fresh.copy(schemaVersion = current)
    }

    fun encode(profile: ProfileSnapshot): ByteArray = profileJson(profile).toByteArray(Charsets.UTF_8)

    private fun decode(obj: Json.Obj): ProfileSnapshot {
        val settings = obj.obj("settings") ?: throw SaveException.Corrupt
        val presets = obj.array("presets") ?: throw SaveException.Corrupt
        val weapon = obj.obj("weaponXp") ?: Json.Obj(emptyMap())
        return ProfileSnapshot(
            schemaVersion = obj.int("schemaVersion") ?: throw SaveException.Corrupt,
            seed = obj.ulong("seed") ?: throw SaveException.Corrupt,
            xp = obj.int("xp") ?: 0,
            kills = obj.int("kills") ?: 0,
            deaths = obj.int("deaths") ?: 0,
            plants = obj.int("plants") ?: 0,
            defuses = obj.int("defuses") ?: 0,
            wins = obj.int("wins") ?: 0,
            weaponXp = weapon.fields.mapValues { (_, value) -> (value as? Json.Num)?.raw?.toIntOrNull() ?: 0 },
            presets = presets.items.map { item ->
                val row = item as? Json.Obj ?: throw SaveException.Corrupt
                LoadoutPreset(
                    primary = row.str("primary") ?: WeaponId.LEISTE.raw,
                    camo = row.str("camo") ?: CamoId.BONE.raw,
                    left = row.str("left") ?: AttachmentId.DAEMPFER.raw,
                    right = row.str("right") ?: AttachmentId.STUETZE.raw
                )
            },
            settings = SettingsSnapshot(
                curve = settings.str("curve") ?: "mild",
                fov = settings.int("fov") ?: Tuning.fovDefault,
                gyro = settings.bool("gyro") ?: false,
                aimAssist = settings.int("aimAssist") ?: 0,
                haptics = settings.bool("haptics") ?: true,
                palette = settings.str("palette") ?: PaletteId.STANDARD.raw,
                reducedMotion = settings.bool("reducedMotion") ?: false,
                subtitles = settings.bool("subtitles") ?: true,
                leftHand = settings.bool("leftHand") ?: false,
                tier = settings.int("tier") ?: 2,
                graphics = settings.str("graphics") ?: "high"
            ),
            tutorialDone = obj.bool("tutorialDone") ?: false
        )
    }

    private fun profileJson(profile: ProfileSnapshot): String {
        val weapons = profile.weaponXp.entries.joinToString(",") { (key, value) ->
            "${Json.quote(key)}:$value"
        }
        val presets = profile.presets.joinToString(",") { preset ->
            "{" +
                "\"primary\":${Json.quote(preset.primary)}," +
                "\"camo\":${Json.quote(preset.camo)}," +
                "\"left\":${Json.quote(preset.left)}," +
                "\"right\":${Json.quote(preset.right)}" +
                "}"
        }
        val settings = profile.settings
        return buildString {
            append("{\"schemaVersion\":").append(profile.schemaVersion)
            append(",\"seed\":").append(profile.seed.toString())
            append(",\"xp\":").append(profile.xp)
            append(",\"kills\":").append(profile.kills)
            append(",\"deaths\":").append(profile.deaths)
            append(",\"plants\":").append(profile.plants)
            append(",\"defuses\":").append(profile.defuses)
            append(",\"wins\":").append(profile.wins)
            append(",\"weaponXp\":{").append(weapons).append('}')
            append(",\"presets\":[").append(presets).append(']')
            append(",\"settings\":{")
            append("\"curve\":").append(Json.quote(settings.curve))
            append(",\"fov\":").append(settings.fov)
            append(",\"gyro\":").append(settings.gyro)
            append(",\"aimAssist\":").append(settings.aimAssist)
            append(",\"haptics\":").append(settings.haptics)
            append(",\"palette\":").append(Json.quote(settings.palette))
            append(",\"reducedMotion\":").append(settings.reducedMotion)
            append(",\"subtitles\":").append(settings.subtitles)
            append(",\"leftHand\":").append(settings.leftHand)
            append(",\"tier\":").append(settings.tier)
            append(",\"graphics\":").append(Json.quote(settings.graphics))
            append("},\"tutorialDone\":").append(profile.tutorialDone).append('}')
        }
    }
}

/** Small JSON reader for the profile envelope. No network and no extra library. */
sealed class Json {
    data class Obj(val fields: Map<String, Json>) : Json()
    data class Arr(val items: List<Json>) : Json()
    data class Num(val raw: String) : Json()
    data class Str(val value: String) : Json()
    data class Bool(val value: Boolean) : Json()
    data object Null : Json()

    companion object {
        fun quote(value: String): String {
            val out = StringBuilder(value.length + 2)
            out.append('"')
            for (ch in value) {
                when (ch) {
                    '\\' -> out.append("\\\\")
                    '"' -> out.append("\\\"")
                    else -> out.append(ch)
                }
            }
            out.append('"')
            return out.toString()
        }

        fun parse(text: String): Json = Parser(text).parseValue()
    }
}

private class Parser(private val text: String) {
    private var i = 0

    fun parseValue(): Json {
        skip()
        if (i >= text.length) throw SaveException.Corrupt
        return when (text[i]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> Json.Str(parseString())
            't' -> { expect("true"); Json.Bool(true) }
            'f' -> { expect("false"); Json.Bool(false) }
            'n' -> { expect("null"); Json.Null }
            else -> parseNumber()
        }
    }

    private fun parseObject(): Json.Obj {
        expect("{")
        val fields = LinkedHashMap<String, Json>()
        skip()
        if (peek('}')) {
            i += 1
            return Json.Obj(fields)
        }
        while (true) {
            skip()
            val key = parseString()
            skip()
            expect(":")
            fields[key] = parseValue()
            skip()
            if (peek('}')) {
                i += 1
                break
            }
            expect(",")
        }
        return Json.Obj(fields)
    }

    private fun parseArray(): Json.Arr {
        expect("[")
        val items = ArrayList<Json>()
        skip()
        if (peek(']')) {
            i += 1
            return Json.Arr(items)
        }
        while (true) {
            items.add(parseValue())
            skip()
            if (peek(']')) {
                i += 1
                break
            }
            expect(",")
        }
        return Json.Arr(items)
    }

    private fun parseString(): String {
        expect("\"")
        val out = StringBuilder()
        while (i < text.length) {
            val ch = text[i]
            i += 1
            when (ch) {
                '"' -> return out.toString()
                '\\' -> {
                    if (i >= text.length) throw SaveException.Corrupt
                    out.append(text[i])
                    i += 1
                }
                else -> out.append(ch)
            }
        }
        throw SaveException.Corrupt
    }

    private fun parseNumber(): Json.Num {
        val start = i
        if (peek('-')) i += 1
        while (i < text.length && (text[i].isDigit() || text[i] == '.')) i += 1
        if (start == i) throw SaveException.Corrupt
        return Json.Num(text.substring(start, i))
    }

    private fun skip() {
        while (i < text.length && text[i].isWhitespace()) i += 1
    }

    private fun peek(ch: Char): Boolean = i < text.length && text[i] == ch

    private fun expect(token: String) {
        skip()
        if (!text.startsWith(token, i)) throw SaveException.Corrupt
        i += token.length
    }
}

private fun Json.Obj.int(key: String): Int? = (fields[key] as? Json.Num)?.raw?.toIntOrNull()
private fun Json.Obj.ulong(key: String): ULong? = (fields[key] as? Json.Num)?.raw?.toULongOrNull()
private fun Json.Obj.str(key: String): String? = (fields[key] as? Json.Str)?.value
private fun Json.Obj.bool(key: String): Boolean? = (fields[key] as? Json.Bool)?.value
private fun Json.Obj.obj(key: String): Json.Obj? = fields[key] as? Json.Obj
private fun Json.Obj.array(key: String): Json.Arr? = fields[key] as? Json.Arr
