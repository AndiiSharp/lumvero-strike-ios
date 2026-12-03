package digital.lumvero.strike.core.ai

import digital.lumvero.strike.core.math.PCG32
import digital.lumvero.strike.core.weapons.BotState
import digital.lumvero.strike.core.weapons.Tier
import digital.lumvero.strike.core.weapons.Tuning

/** Spec 11. Seven states. The sim applies the decision; this function only chooses. */
class Sense {
    var visibleEnemy: Boolean = false
    var heard: Boolean = false
    var health: Int = Tuning.healthStart
    var ammo: Int = 30
    var mag: Int = 30
    var recent: Boolean = false
    var atSite: Boolean = false
    var bombDown: Boolean = false
    var attacker: Boolean = false
    var enemyClose: Boolean = false
    var corner: Boolean = false
    var flankReady: Boolean = false
    var goalX: Int = 0
    var goalY: Int = 0
    var enemyX: Int = 0
    var enemyY: Int = 0
    var enemyZ: Int = 0
    var enemyDist: Int = 0
    var nextX: Int = 0
    var nextY: Int = 0
    var flankX: Int = 0
    var flankY: Int = 0
    var homeX: Int = 0
    var homeY: Int = 0

    fun lastSeen(x: Int, y: Int) {
        if (!visibleEnemy && !heard) {
            goalX = x
            goalY = y
        }
    }
}

data class Decision(
    val state: BotState,
    val aimX: Int,
    val aimY: Int,
    val aimZ: Int,
    val move: Boolean,
    val fire: Boolean = false,
    val ads: Boolean = false,
    val reload: Boolean = false,
    val use: Boolean = false
)

object BotBrain {
    fun decide(sense: Sense, tier: Tier, rng: PCG32): Decision {
        if (sense.health <= Tuning.retreatHealth && tier.level >= 2 && sense.recent) {
            return aim(BotState.RETREAT, sense.homeX, sense.homeY, Tuning.standEye, true)
        }
        if (sense.ammo <= 0 || (sense.ammo * Tuning.magQuarter < sense.mag && !sense.visibleEnemy)) {
            return aim(BotState.RELOAD, sense.goalX, sense.goalY, Tuning.standEye, false, reload = true)
        }
        if (sense.attacker && sense.atSite && !sense.bombDown && !sense.enemyClose) {
            return aim(BotState.PLANT, sense.goalX, sense.goalY, Tuning.standEye, false, use = true)
        }
        if (!sense.attacker && sense.bombDown && sense.atSite) {
            return aim(BotState.PLANT, sense.goalX, sense.goalY, Tuning.standEye, false, use = true)
        }
        if (sense.visibleEnemy) {
            val roll = rng.below(100)
            if (roll < tier.flank && sense.flankReady) {
                return aim(BotState.FLANK, sense.flankX, sense.flankY, sense.enemyZ, true, fire = false)
            }
            val ads = sense.enemyDist > Tuning.adsDistance
            return aim(BotState.ENGAGE, sense.enemyX, sense.enemyY, sense.enemyZ, true, fire = true, ads = ads)
        }
        if (sense.heard) {
            return aim(BotState.INVESTIGATE, sense.goalX, sense.goalY, Tuning.standEye, true)
        }
        if (tier.preaim && sense.corner) {
            return aim(BotState.PATROL, sense.nextX, sense.nextY, Tuning.standEye, true)
        }
        return aim(BotState.PATROL, sense.goalX, sense.goalY, Tuning.standEye, true)
    }

    fun aimError(tier: Tier, rng: PCG32): Int {
        if (tier.error <= 0) return 0
        val span = tier.error
        return rng.below(span * 2) - span
    }

    private fun aim(
        state: BotState,
        x: Int,
        y: Int,
        z: Int,
        move: Boolean,
        fire: Boolean = false,
        ads: Boolean = false,
        reload: Boolean = false,
        use: Boolean = false
    ) = Decision(state, x, y, z, move, fire, ads, reload, use)
}
