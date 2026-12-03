package digital.lumvero.strike.core.progress

import digital.lumvero.strike.core.weapons.Tuning

/** Spec 13. XP in, rank and unlocks out. No currency. */
object Progress {
    fun awardKill(): Int = Tuning.killXp
    fun awardWin(): Int = Tuning.winXp
    fun awardPlant(): Int = Tuning.plantXp
    fun awardDefuse(): Int = Tuning.defuseXp
    fun weaponXp(damage: Int): Int = damage / Tuning.weaponXpDiv
}
