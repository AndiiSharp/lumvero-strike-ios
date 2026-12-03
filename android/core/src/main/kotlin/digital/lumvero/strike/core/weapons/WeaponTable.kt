package digital.lumvero.strike.core.weapons

/** Spec 6.13–6.21. One row per invented weapon. No copied damage table. */
data class WeaponStats(
    val id: WeaponId,
    val klass: WeaponClass,
    var damage: Int,
    var interval: Int,
    var mag: Int,
    var reserve: Int,
    var reload: Int,
    var adsTicks: Int,
    var hipSpread: Int,
    var adsSpread: Int,
    var recoilV: Int,
    var recoilL: Int,
    var firstNum: Int,
    var firstDen: Int,
    var recover: Int,
    var fallStart: Int,
    var fallEnd: Int,
    var fallMinBps: Int,
    var pellets: Int,
    var shell: Int,
    var noise: Int,
    var range: Int,
    var fuse: Int,
    var blast: Int,
    var edge: Int,
    var length: Int,
    var caliberKey: String
) {
    val projectile: Boolean
        get() = klass == WeaponClass.FRAG || klass == WeaponClass.FLASH || klass == WeaponClass.SMOKE
}

object WeaponTable {
    val all: List<WeaponStats> = listOf(
        row(WeaponId.KANTE, WeaponClass.KNIFE, 55, 28, 0, 0, 0, 8, 0, 0, 0, 0, 1, 1, 1, 0, 0, 0, 1, 0, 0, 1700, 0, 0, 0, 700, ""),
        row(WeaponId.ZUNDER, WeaponClass.PISTOL, 28, 14, 12, 48, 78, 10, 420, 80, 280, 90, 8, 10, 36, 18000, 40000, 70, 1, 0, 9000, 50000, 0, 0, 0, 280, "9x19"),
        row(WeaponId.RASPEL, WeaponClass.SMG, 16, 4, 30, 90, 96, 12, 520, 180, 160, 140, 7, 10, 20, 12000, 30000, 55, 1, 0, 14000, 45000, 0, 0, 0, 520, "9x19"),
        row(WeaponId.TAKTELLE, WeaponClass.SMG, 19, 5, 24, 72, 90, 11, 400, 120, 190, 70, 65, 100, 24, 14000, 32000, 60, 1, 0, 12000, 48000, 0, 0, 0, 480, "9x19"),
        row(WeaponId.LEISTE, WeaponClass.RIFLE, 22, 6, 30, 90, 108, 14, 300, 60, 210, 80, 1, 2, 26, 20000, 45000, 75, 1, 0, 16000, 70000, 0, 0, 0, 640, "5.56"),
        row(WeaponId.GRAT, WeaponClass.RIFLE, 18, 5, 36, 108, 120, 16, 360, 90, 240, 150, 3, 5, 30, 16000, 38000, 65, 1, 0, 17000, 60000, 0, 0, 0, 660, "5.56"),
        row(WeaponId.SAEULE, WeaponClass.RIFLE, 27, 8, 24, 72, 114, 18, 260, 40, 320, 50, 45, 100, 40, 24000, 50000, 80, 1, 0, 15000, 75000, 0, 0, 0, 720, "5.56"),
        row(WeaponId.LOT, WeaponClass.DMR, 41, 18, 10, 40, 126, 20, 200, 15, 520, 40, 1, 1, 65, 30000, 70000, 90, 1, 0, 20000, 90000, 0, 0, 0, 780, "7.62"),
        row(WeaponId.KEIL, WeaponClass.SHOTGUN, 9, 42, 6, 24, 36, 16, 900, 620, 700, 0, 1, 1, 90, 8000, 18000, 40, 8, 36, 8000, 22000, 0, 0, 0, 600, "12"),
        row(WeaponId.WURFKERN, WeaponClass.FRAG, 90, 40, 1, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 1, 100, 1, 0, 18000, 0, 90, 4500, 12, 240, ""),
        row(WeaponId.BLITZKAPSEL, WeaponClass.FLASH, 0, 40, 1, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 1, 100, 1, 0, 16000, 0, 70, 8000, 0, 220, ""),
        row(WeaponId.NEBELMARKE, WeaponClass.SMOKE, 0, 40, 1, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 1, 100, 1, 0, 8000, 0, 50, 3500, 0, 240, "")
    )

    fun stats(id: WeaponId): WeaponStats = all.firstOrNull { it.id == id } ?: all[4]

    fun with(base: WeaponStats, attachments: List<AttachmentId>): WeaponStats {
        val copy = base.copy()
        for (item in attachments) {
            when (item) {
                AttachmentId.DAEMPFER -> copy.noise = copy.noise * 60 / 100
                AttachmentId.STUETZE -> copy.recoilV = copy.recoilV * 80 / 100
                AttachmentId.GLAS -> copy.adsTicks = maxOf(4, copy.adsTicks * 70 / 100)
                AttachmentId.KASTEN -> if (copy.mag > 1) copy.mag = copy.mag * 120 / 100
            }
        }
        return copy
    }
}

private fun row(
    id: WeaponId,
    klass: WeaponClass,
    damage: Int,
    interval: Int,
    mag: Int,
    reserve: Int,
    reload: Int,
    ads: Int,
    hip: Int,
    adsSpread: Int,
    recoilV: Int,
    recoilL: Int,
    firstNum: Int,
    firstDen: Int,
    recover: Int,
    fallStart: Int,
    fallEnd: Int,
    fallMin: Int,
    pellets: Int,
    shell: Int,
    noise: Int,
    range: Int,
    fuse: Int,
    blast: Int,
    edge: Int,
    length: Int,
    caliber: String
) = WeaponStats(
    id, klass, damage, interval, mag, reserve, reload, ads, hip, adsSpread,
    recoilV, recoilL, firstNum, firstDen, recover, fallStart, fallEnd, fallMin * 100,
    pellets, shell, noise, range, fuse, blast, edge, length, caliber
)
