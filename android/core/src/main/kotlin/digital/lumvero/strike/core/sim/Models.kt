package digital.lumvero.strike.core.sim

import digital.lumvero.strike.core.weapons.AttachmentId
import digital.lumvero.strike.core.weapons.Callout
import digital.lumvero.strike.core.weapons.HordeKind
import digital.lumvero.strike.core.weapons.MapId
import digital.lumvero.strike.core.weapons.Mode
import digital.lumvero.strike.core.weapons.Phase
import digital.lumvero.strike.core.weapons.Team
import digital.lumvero.strike.core.weapons.Tuning
import digital.lumvero.strike.core.weapons.WeaponClass
import digital.lumvero.strike.core.weapons.WeaponId
import digital.lumvero.strike.core.weapons.Zone

data class PlayerInput(
    var moveX: Int,
    var moveY: Int,
    var lookYaw: Int,
    var lookPitch: Int,
    var fire: Boolean,
    var ads: Boolean,
    var crouch: Boolean,
    var reload: Boolean,
    var use: Boolean,
    var lean: Int,
    var slot: Int
) {
    companion object {
        val idle = PlayerInput(0, 0, 0, 0, false, false, false, false, false, 0, 0)
    }
}

sealed class SimEvent {
    data class Hit(val shooter: Int, val victim: Int, val amount: Int, val head: Boolean) : SimEvent()
    data class Killed(val killer: Int, val victim: Int) : SimEvent()
    data class Fired(val actor: Int) : SimEvent()
    data class ReloadDone(val actor: Int) : SimEvent()
    data class Threw(val actor: Int) : SimEvent()
    data class RoundWon(val team: Team?) : SimEvent()
    data class CalloutEv(val actor: Int, val callout: Callout) : SimEvent()
    data class WaveCleared(val wave: Int) : SimEvent()
    data object HordeWon : SimEvent()
}

data class Noise(val x: Int, val y: Int, val radius: Int)

class Actor(
    var team: Team,
    var human: Boolean,
    var dummy: Boolean,
    var horde: HordeKind?,
    var alive: Boolean,
    var x: Int,
    var y: Int,
    var feet: Int,
    var yaw: Int,
    var pitch: Int,
    var velX: Int,
    var velY: Int,
    var lean: Int,
    var crouch: Boolean,
    var health: Int,
    var armor: Int,
    var slot: Int,
    var mag: IntArray,
    var reserve: IntArray,
    var cooldown: Int,
    var reload: Int,
    var ads: Int,
    var recoil: Recoil,
    var bandage: Int,
    var bandageUsed: Boolean,
    var flash: Int,
    var respawn: Int,
    var plant: Int,
    var reaction: Int,
    var burst: Int,
    var pause: Int,
    var memory: Int,
    var lastX: Int,
    var lastY: Int,
    var kills: Int,
    var path: MutableList<Int>,
    var pathAge: Int,
    var hurt: Boolean,
    var using: Boolean,
    var weapons: MutableList<WeaponId>,
    var leanOffset: Int = 0,
    var attachments: MutableList<AttachmentId> = mutableListOf()
)

class Flying(
    var x: Int,
    var y: Int,
    var z: Int,
    var vx: Int,
    var vy: Int,
    var vz: Int,
    var fuse: Int,
    var kind: WeaponClass,
    var owner: Int,
    var grav: Int
)

data class MatchConfig(
    var mode: Mode,
    var map: MapId,
    var tier: Int = 2,
    var seed: ULong = 1uL,
    var human: Boolean = true,
    var xp: Int = 0,
    var primary: WeaponId = WeaponId.LEISTE
)

class TutorialState {
    var yawTravel: Int = 0
    var moved: Boolean = false
    var hits: Int = 0
    var peeked: Boolean = false
    var skipped: Boolean = false

    val done: Boolean
        get() = skipped || (yawTravel >= Tuning.lookGate && moved && hits >= Tuning.tutorialHits && peeked)

    fun note(yawDelta: Int, onPad: Boolean, hit: Boolean, lean: Int) {
        yawTravel += kotlin.math.abs(yawDelta)
        if (onPad) moved = true
        if (hit) hits += 1
        if (hit && kotlin.math.abs(lean) >= Tuning.peekLean) peeked = true
    }
}

data class HitResult(
    val actor: Int?,
    val distance: Int,
    val zone: Zone,
    val x: Int,
    val y: Int,
    val z: Int
)
