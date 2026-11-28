import Observation
import UIKit
import LumveroCore

@MainActor
@Observable
final class MatchDriver {
    var sim: MatchSim
    var input: PlayerInput
    var paused = false
    var demo: Bool
    var allowHaptics: Bool
    var assistTier: Int
    var hitFlash = 0
    var hurtFlash = 0
    var bannerKey = ""
    var bannerLife = 0
    var calloutKey = ""
    var calloutLife = 0
    var holdFire = false
    var holdUse = false
    var deaths = 0
    var plants = 0
    var defuses = 0
    var gyro: GyroFeed?
    let pad = ControllerFeed()
    var onEnd: (@MainActor (MatchDriver) -> Void)?
    private var stuck = 0
    private var lastX: Int32 = 0
    private var lastY: Int32 = 0
    private var reported = false
    private let tapLight = UIImpactFeedbackGenerator(style: .light)
    private let tapRigid = UIImpactFeedbackGenerator(style: .rigid)
    private let tapMedium = UIImpactFeedbackGenerator(style: .medium)
    private let tapHeavy = UIImpactFeedbackGenerator(style: .heavy)

    init(mode: Mode, map: MapId, seed: UInt64, primary: WeaponId) {
        var built = MatchSim(MatchConfig(mode: mode, map: map, seed: seed, human: true, primary: primary))
        DemoPilot.face(&built)
        sim = built
        input = InputBlank.idle
        demo = false
        allowHaptics = true
        assistTier = 0
        tapLight.prepare()
        tapRigid.prepare()
        tapMedium.prepare()
        tapHeavy.prepare()
    }

    var hot: Bool { sim.reticleHot(0) }

    func tick() {
        guard !paused, !sim.ended else { return }
        if demo {
            input = DemoPilot.steer(sim, stuck: stuck)
        } else if pad.apply(&input, fire: &holdFire, use: &holdUse) {
            nextSlot()
        }
        if holdFire { input.fire = true }
        if holdUse { input.use = true }
        if let gyro {
            let sample = gyro.consume()
            input.lookYaw += sample.yaw
            input.lookPitch += sample.pitch
        }
        input.lookYaw = LookAssist.pull(sim: sim, look: input.lookYaw, tier: assistTier)
        sim.step(input)
        noteEvents()
        decay()
        clearOneShots()
        noteStuck()
        if sim.ended && !reported {
            reported = true
            onEnd?(self)
        }
    }

    func nextSlot() {
        let count = sim.actors.first?.weapons.count ?? 1
        guard count > 0 else { return }
        input.slot = (input.slot + 1) % count
    }

    private func noteEvents() {
        for event in sim.events {
            note(event)
        }
    }

    private func note(_ event: SimEvent) {
        switch event {
        case .hit(let shooter, let victim, _, _):
            noteHit(shooter, victim)
        case .fired(let who) where who == 0:
            pulse(tapLight)
        case .reloadDone(let who) where who == 0:
            pulse(tapMedium)
        case .threw(let who) where who == 0:
            pulse(tapHeavy)
        default:
            noteFlow(event)
        }
    }

    private func noteHit(_ shooter: Int, _ victim: Int) {
        if shooter == 0 { hitFlash = 12; pulse(tapRigid) }
        if victim == 0 { hurtFlash = 12 }
    }

    private func noteFlow(_ event: SimEvent) {
        switch event {
        case .roundWon:
            showBanner("match.round")
            pulse(tapHeavy)
        case .hordeWon:
            showBanner("match.ended")
            pulse(tapHeavy)
        case .waveCleared:
            showBanner("match.wave")
        case .killed(_, let victim) where victim == 0:
            deaths += 1
        case .callout(let who, let call):
            noteCallout(who, call)
        default:
            break
        }
    }

    private func noteCallout(_ who: Int, _ call: Callout) {
        if who == 0, call == .planted { plants += 1 }
        if who == 0, call == .defusing { defuses += 1 }
        calloutKey = "callout.\(call.rawValue)"
        calloutLife = 90
    }

    private func showBanner(_ key: String) {
        bannerKey = key
        bannerLife = 120
    }

    private func pulse(_ generator: UIImpactFeedbackGenerator) {
        guard allowHaptics else { return }
        generator.impactOccurred()
        generator.prepare()
    }

    private func decay() {
        if hitFlash > 0 { hitFlash -= 1 }
        if hurtFlash > 0 { hurtFlash -= 1 }
        if bannerLife > 0 {
            bannerLife -= 1
            if bannerLife == 0 { bannerKey = "" }
        }
        if calloutLife > 0 {
            calloutLife -= 1
            if calloutLife == 0 { calloutKey = "" }
        }
    }

    private func clearOneShots() {
        input.lookYaw = 0
        input.lookPitch = 0
        input.fire = false
        input.reload = false
        input.use = false
        input.lean = 0
    }

    private func noteStuck() {
        guard let me = sim.actors.first else { return }
        if me.x == lastX && me.y == lastY { stuck += 1 } else { stuck = 0 }
        lastX = me.x
        lastY = me.y
    }
}
