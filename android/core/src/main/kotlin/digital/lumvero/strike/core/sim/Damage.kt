package digital.lumvero.strike.core.sim

import digital.lumvero.strike.core.math.Trig
import digital.lumvero.strike.core.weapons.Tuning
import digital.lumvero.strike.core.weapons.WeaponStats
import digital.lumvero.strike.core.weapons.Zone

/** Spec 3. Zone multipliers and front-only armor. */
object DamageModel {
    fun zone(feet: Int, height: Int, impactZ: Int): Zone {
        val rel = impactZ - feet
        val headLine = height * (100 - Tuning.headTopPercent) / 100
        val limbLine = height * (100 - Tuning.headTopPercent - Tuning.torsoPercent) / 100
        if (rel >= headLine) return Zone.HEAD
        if (rel >= limbLine) return Zone.TORSO
        return Zone.LIMB
    }

    class ArmorBox(var value: Int)

    fun dealt(raw: Int, zone: Zone, front: Boolean, armor: ArmorBox): Int {
        val mult = when (zone) {
            Zone.HEAD -> Tuning.headBps
            Zone.TORSO -> Tuning.torsoBps
            Zone.LIMB -> Tuning.limbBps
        }
        var amount = raw * mult / 10000
        if (raw > 0 && amount < 1) amount = 1
        if (zone != Zone.HEAD && front && armor.value > 0) {
            val want = amount * Tuning.armorAbsorbBps / 10000
            val used = minOf(armor.value, want)
            armor.value -= used
            amount -= used
        }
        return maxOf(0, amount)
    }

    fun falloff(damage: Int, distance: Int, weapon: WeaponStats): Int {
        if (weapon.fallEnd <= weapon.fallStart) return damage
        if (distance <= weapon.fallStart) return damage
        if (distance >= weapon.fallEnd) return damage * weapon.fallMinBps / 10000
        val span = weapon.fallEnd - weapon.fallStart
        val along = distance - weapon.fallStart
        val drop = 10000 - weapon.fallMinBps
        val bps = 10000 - drop * along / span
        return damage * bps / 10000
    }

    fun front(yaw: Int, shotX: Int, shotY: Int): Boolean {
        val facingX = Trig.cos(yaw)
        val facingY = Trig.sin(yaw)
        val dot = facingX.toLong() * shotX + facingY.toLong() * shotY
        return dot < 0
    }
}

/** Spec 6.14. Vertical rise, alternating lateral sign, reset after the idle window. */
class Recoil {
    var pitch: Int = 0
    var yaw: Int = 0
    var index: Int = 0
    var idle: Int = 0

    fun fired(stats: WeaponStats) {
        val den = maxOf(stats.firstDen, 1)
        val num = if (index == 0) stats.firstNum else den
        pitch += stats.recoilV * num / den
        val sign = if (index % 2 == 0) 1 else -1
        yaw += sign * stats.recoilL * num / den
        index += 1
        idle = 0
    }

    fun recover(stats: WeaponStats) {
        idle += 1
        if (idle >= Tuning.recoilIdle) index = 0
        pitch = approach(pitch, stats.recover)
        yaw = approach(yaw, stats.recover)
    }

    private fun approach(value: Int, step: Int): Int {
        if (value > 0) return maxOf(0, value - step)
        if (value < 0) return minOf(0, value + step)
        return 0
    }
}
