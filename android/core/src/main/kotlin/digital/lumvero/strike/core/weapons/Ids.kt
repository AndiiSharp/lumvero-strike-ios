package digital.lumvero.strike.core.weapons

/** Spec 6. Invented weapon identities. The trigger never switches on the name. */
enum class WeaponId(val raw: String) {
    KANTE("kante"),
    ZUNDER("zunder"),
    RASPEL("raspel"),
    TAKTELLE("taktelle"),
    LEISTE("leiste"),
    GRAT("grat"),
    SAEULE("saeule"),
    LOT("lot"),
    KEIL("keil"),
    WURFKERN("wurfkern"),
    BLITZKAPSEL("blitzkapsel"),
    NEBELMARKE("nebelmarke");

    val displayKey: String get() = "weapon.$raw"

    companion object {
        fun from(raw: String): WeaponId = entries.firstOrNull { it.raw == raw } ?: LEISTE
    }
}

enum class WeaponClass(val raw: String) {
    KNIFE("knife"),
    PISTOL("pistol"),
    SMG("smg"),
    RIFLE("rifle"),
    DMR("dmr"),
    SHOTGUN("shotgun"),
    FRAG("frag"),
    FLASH("flash"),
    SMOKE("smoke")
}

enum class AttachmentId(val raw: String) {
    DAEMPFER("daempfer"),
    STUETZE("stuetze"),
    GLAS("glas"),
    KASTEN("kasten");

    companion object {
        fun from(raw: String): AttachmentId = entries.firstOrNull { it.raw == raw } ?: DAEMPFER
    }
}

enum class CamoId(val raw: String) {
    FROST("frost"),
    EMBER("ember"),
    BONE("bone"),
    HAZARD("hazard");

    companion object {
        fun from(raw: String): CamoId = entries.firstOrNull { it.raw == raw } ?: BONE
    }
}

enum class Team(val raw: String) {
    NORDLICHT("nordlicht"),
    SUEDWALL("suedwall");

    val opponent: Team get() = if (this == NORDLICHT) SUEDWALL else NORDLICHT
}

enum class Mode(val raw: String) {
    GEFECHT("gefecht"),
    OBJEKT("objekt"),
    SCHARF("scharf"),
    DEATHMATCH("deathmatch"),
    SCHWARM("schwarm")
}

enum class MapId(val raw: String) {
    LANGHOF("langhof"),
    RINGGASSE("ringgasse"),
    TURMWERK("turmwerk"),
    KERNHOF("kernhof"),
    BRUCHHALLE("bruchhalle"),
    FIRSTGRAT("firstgrat"),
    WERKHOF("werkhof")
}

/** Spec 19. Original horde creatures. */
enum class HordeKind(val raw: String) {
    HUSCHER("huscher"),
    KLOPFER("klopfer"),
    WAELZER("waelzer")
}

enum class Zone(val raw: String) {
    HEAD("head"),
    TORSO("torso"),
    LIMB("limb")
}

enum class Callout(val raw: String) {
    CONTACT("contact"),
    LOST("lost"),
    RELOADING("reloading"),
    PLANTED("planted"),
    DEFUSING("defusing"),
    FLASHED("flashed"),
    HOLDING("holding")
}

enum class SurfaceKind(val raw: String) {
    STONE("stone"),
    METAL("metal"),
    WOOD("wood")
}

enum class BotState(val raw: String) {
    PATROL("patrol"),
    INVESTIGATE("investigate"),
    ENGAGE("engage"),
    FLANK("flank"),
    RETREAT("retreat"),
    RELOAD("reload"),
    PLANT("plant")
}

enum class Phase(val raw: String) {
    FREEZE("freeze"),
    LIVE("live"),
    RESOLVE("resolve"),
    INTERMISSION("intermission")
}

enum class PropRole(val raw: String) {
    FLOOR("floor"),
    WALL("wall"),
    CRATE("crate"),
    LOW("low"),
    RAMP("ramp"),
    DOOR("door"),
    PILASTER("pilaster")
}

enum class PaletteId(val raw: String) {
    STANDARD("standard"),
    DEUTERANOPIA("deuteranopia"),
    PROTANOPIA("protanopia"),
    TRITANOPIA("tritanopia");

    companion object {
        fun from(raw: String): PaletteId = entries.firstOrNull { it.raw == raw } ?: STANDARD
    }
}
