package digital.lumvero.strike.core.weapons

/** Spec 11.4. Five tiers. Tier 1 is a gallery. Tier 5 pre-aims. */
data class Tier(
    val level: Int,
    val reaction: Int,
    val error: Int,
    val hearing: Int,
    val flank: Int,
    val burst: Int
) {
    val preaim: Boolean get() = level >= 4
}

object DifficultyTable {
    val all: List<Tier> = listOf(
        Tier(1, 28, 1800, 6000, 5, 12),
        Tier(2, 20, 1100, 10000, 15, 8),
        Tier(3, 14, 640, 14000, 30, 6),
        Tier(4, 9, 320, 18000, 45, 4),
        Tier(5, 5, 120, 24000, 65, 3)
    )

    fun tier(level: Int): Tier = all[level.coerceIn(1, 5) - 1]
}

/** Spec 13. Ranks, unlock gates, and the three preset slots. */
object RankTable {
    val names: List<String> = listOf(
        "Anwaerter", "Laeufer", "Spaeher", "Schuetze", "Kanten",
        "Markeur", "Riegel", "Lotse", "First", "Nordmark"
    )

    fun index(xp: Int): Int {
        var found = 0
        for ((offset, gate) in Tuning.rankXp.withIndex()) {
            if (xp >= gate) found = offset
        }
        return found
    }

    fun key(xp: Int): String = "rank.${names[index(xp)]}"
}

object UnlockTable {
    val primaryGates: List<Pair<WeaponId, Int>> = listOf(
        WeaponId.LEISTE to 0,
        WeaponId.RASPEL to 200,
        WeaponId.TAKTELLE to 600,
        WeaponId.KEIL to 800,
        WeaponId.GRAT to 1000,
        WeaponId.SAEULE to 1600,
        WeaponId.LOT to 2400
    )

    fun primaries(xp: Int): List<WeaponId> = primaryGates.filter { xp >= it.second }.map { it.first }

    fun attachments(level: Int): List<AttachmentId> {
        val list = ArrayList<AttachmentId>()
        if (level >= 2) list.add(AttachmentId.DAEMPFER)
        if (level >= 4) list.add(AttachmentId.STUETZE)
        if (level >= 6) list.add(AttachmentId.GLAS)
        if (level >= 6) list.add(AttachmentId.KASTEN)
        return list
    }

    fun camos(level: Int): List<CamoId> {
        val list = ArrayList<CamoId>()
        list.add(CamoId.BONE)
        if (level >= 3) list.add(CamoId.FROST)
        if (level >= 7) list.add(CamoId.EMBER)
        if (level >= 7) list.add(CamoId.HAZARD)
        return list
    }

    fun level(weaponXp: Int): Int = minOf(Tuning.weaponLevelCap, weaponXp / Tuning.weaponLevelXp)
}

data class RGB(val r: Int, val g: Int, val b: Int) {
    fun packed(): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/** Spec 14.6 and 15. Original team tints, not national colors. */
object PaletteTable {
    val ink = RGB(16, 17, 20)
    val bone = RGB(232, 228, 218)
    val hazard = RGB(226, 87, 30)
    val cold = RGB(76, 127, 168)

    fun nord(id: PaletteId): RGB = when (id) {
        PaletteId.STANDARD -> cold
        PaletteId.DEUTERANOPIA -> RGB(0, 114, 178)
        PaletteId.PROTANOPIA -> RGB(0, 90, 181)
        PaletteId.TRITANOPIA -> RGB(0, 158, 115)
    }

    fun sued(id: PaletteId): RGB = when (id) {
        PaletteId.STANDARD -> hazard
        PaletteId.DEUTERANOPIA -> RGB(230, 159, 0)
        PaletteId.PROTANOPIA -> RGB(213, 94, 0)
        PaletteId.TRITANOPIA -> RGB(204, 121, 167)
    }
}

/** Spec 16. Filter recipes. The audio engine reads these and owns no samples. */
data class ToneRecipe(
    val key: String,
    val milliseconds: Int,
    val cutoff: Int,
    val decay: Int,
    val noise: Int,
    val tone: Int
)

object ToneTable {
    val all: List<ToneRecipe> = listOf(
        ToneRecipe("knife", 90, 1800, 40, 30, 220),
        ToneRecipe("pistol", 140, 2400, 70, 80, 180),
        ToneRecipe("smg", 80, 3200, 35, 90, 140),
        ToneRecipe("rifle", 120, 2100, 55, 75, 110),
        ToneRecipe("dmr", 200, 1400, 90, 60, 90),
        ToneRecipe("shotgun", 220, 900, 80, 100, 70),
        ToneRecipe("frag", 400, 400, 120, 100, 50),
        ToneRecipe("flash", 160, 5000, 30, 40, 880),
        ToneRecipe("smoke", 260, 700, 100, 50, 60),
        ToneRecipe("stone", 70, 1500, 40, 70, 200),
        ToneRecipe("metal", 90, 4000, 50, 40, 640),
        ToneRecipe("wood", 80, 1100, 45, 55, 300),
        ToneRecipe("round", 500, 600, 140, 20, 440)
    )

    fun recipe(key: String): ToneRecipe = all.firstOrNull { it.key == key } ?: all[0]

    fun weapon(klass: WeaponClass): ToneRecipe = recipe(if (klass.raw == "rifle") "rifle" else klass.raw)
}
