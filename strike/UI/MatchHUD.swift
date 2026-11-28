import SwiftUI
import LumveroCore

struct MatchHUD: View {
    var driver: MatchDriver
    var tutorial: Bool
    var subtitles: Bool
    var leftHand: Bool
    var curve: String
    var back: () -> Void

    var body: some View {
        ZStack {
            vignette
            crosshair
            VStack(spacing: 8) {
                topBar
                statusLine
                if subtitles && !driver.calloutKey.isEmpty {
                    Text(phrase(driver.calloutKey)).foregroundStyle(Palette.bone).padding(6)
                        .background(Palette.ink.opacity(0.72))
                }
                Spacer()
                if tutorial { tutorialBlock }
                if !driver.bannerKey.isEmpty { banner }
                if let channel { Text(channel).foregroundStyle(Palette.hazard).font(.headline) }
                controls
            }
            .padding(.horizontal, 12)
            .padding(.bottom, 8)
        }
    }

    private var topBar: some View {
        HStack {
            Button(phrase("common.back"), action: back)
                .foregroundStyle(Palette.bone)
                .accessibilityIdentifier("common.back")
            Spacer()
            Text(title).foregroundStyle(Palette.bone).lineLimit(1).minimumScaleFactor(0.6)
            Spacer()
            Text(clock).foregroundStyle(Palette.bone).monospacedDigit()
                .accessibilityIdentifier("hud.phase")
        }
        .padding(8)
        .background(Palette.ink.opacity(0.72))
    }

    private var statusLine: some View {
        HStack {
            Text(health).font(.title2.bold()).foregroundStyle(healthColor).monospacedDigit()
            Text(ammo).foregroundStyle(Palette.bone).monospacedDigit()
            Spacer()
            Text(score).foregroundStyle(Palette.bone).monospacedDigit()
        }
        .padding(.horizontal, 8)
        .padding(.vertical, 4)
        .background(Palette.ink.opacity(0.55))
    }

    private var controls: some View {
        VStack(spacing: 8) {
            HStack {
                if leftHand { look; Spacer(); stick } else { stick; Spacer(); look }
            }
            UtilityBar(crouch: driver.input.crouch, ads: driver.input.ads) { key, held in
                switch key {
                case "crouch": driver.input.crouch.toggle()
                case "ads": driver.input.ads.toggle()
                case "reload": driver.input.reload = true
                case "use": driver.holdUse = held
                case "slot": driver.nextSlot()
                default: break
                }
            }
        }
    }

    private var stick: some View {
        StickPad { x, y in
            driver.input.moveX = x
            driver.input.moveY = y
        }
    }

    private var look: some View {
        LookPad(showFire: driver.hot, curve: curve, stationary: stationary) { yaw, pitch, lean in
            driver.input.lookYaw += yaw
            driver.input.lookPitch += pitch
            if lean != 0 { driver.input.lean = lean }
        } fireDown: { driver.holdFire = $0 }
    }

    private var tutorialBlock: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(phrase(station)).foregroundStyle(Palette.bone)
            Button(phrase("tutorial.skip")) { driver.sim.tutorial.skipped = true }
                .foregroundStyle(Palette.hazard)
                .accessibilityIdentifier("tutorial.skip")
        }
        .padding(8)
        .background(Palette.ink.opacity(0.72))
    }

    private var banner: some View {
        Text(phrase(driver.bannerKey)).font(.title2.bold()).foregroundStyle(Palette.ink)
            .padding(.horizontal, 16).padding(.vertical, 8)
            .background(Palette.hazard)
    }

    private var crosshair: some View {
        ZStack {
            Rectangle().fill(Palette.bone).frame(width: 18, height: 2)
            Rectangle().fill(Palette.bone).frame(width: 2, height: 18)
            if driver.hitFlash > 0 {
                Rectangle().stroke(Palette.hazard, lineWidth: 2).frame(width: 28, height: 28)
            }
        }
        .allowsHitTesting(false)
        .accessibilityIdentifier("hud.crosshair")
    }

    @ViewBuilder private var vignette: some View {
        if driver.hurtFlash > 0 {
            Rectangle().fill(Palette.hazard.opacity(0.28)).ignoresSafeArea().allowsHitTesting(false)
        }
    }

    private var stationary: Bool {
        abs(driver.input.moveX) < 80 && abs(driver.input.moveY) < 80
    }

    private var title: String {
        let map = phrase("map.\(driver.sim.config.map.rawValue)")
        let mode = phrase("mode.\(driver.sim.config.mode.rawValue)")
        return "\(map)  \(mode)"
    }

    private var clock: String {
        let left: Int
        switch driver.sim.phase {
        case .freeze: left = max(0, Tuning.freezeTicks - driver.sim.phaseTick) / 60
        case .live: left = max(0, Tuning.liveTicks - driver.sim.phaseTick) / 60
        case .resolve: left = max(0, Tuning.resolveTicks - driver.sim.phaseTick) / 60
        case .intermission: left = max(0, Tuning.intermissionTicks - driver.sim.phaseTick) / 60
        }
        return "\(phrase(phaseKey)) \(left / 60):\(String(format: "%02d", left % 60))"
    }

    private var phaseKey: String {
        switch driver.sim.phase {
        case .freeze: return "match.freeze"
        case .live: return "match.live"
        case .resolve: return "match.resolve"
        case .intermission: return "match.intermission"
        }
    }

    private var health: String {
        let actor = driver.sim.actors.first
        return "\(actor?.health ?? 0)"
    }

    private var healthColor: Color {
        (driver.sim.actors.first?.health ?? 0) <= Tuning.retreatHealth ? Palette.hazard : Palette.bone
    }

    private var ammo: String {
        guard let actor = driver.sim.actors.first else { return "" }
        let slot = min(actor.slot, actor.mag.count - 1)
        guard slot >= 0 else { return "" }
        let weapon = actor.weapons[slot]
        return "\(phrase(weapon.displayKey))  \(actor.mag[slot])/\(actor.reserve[slot])"
    }

    private var score: String {
        if driver.sim.config.mode == .deathmatch {
            return "\(phrase("profile.kills")) \(driver.sim.actors.first?.kills ?? 0)"
        }
        if driver.sim.config.mode == .schwarm {
            return "\(phrase("match.wave")) \(driver.sim.wave)"
        }
        return "\(driver.sim.roundNord) : \(driver.sim.roundSud)"
    }

    private var channel: String? {
        guard let actor = driver.sim.actors.first, actor.plant > 0 else { return nil }
        let attacking = driver.sim.attackersNord == (actor.team == .nordlicht)
        let defusing = driver.sim.bombPlanted && !attacking
        let total = defusing ? Tuning.defuseTicks : Tuning.plantTicks
        let percent = min(100, actor.plant * 100 / max(total, 1))
        let key = defusing ? "match.defuse" : "match.plant"
        return "\(phrase(key)) \(percent)%"
    }

    private var station: String {
        let state = driver.sim.tutorial
        if state.done { return "tutorial.skip" }
        if state.yawTravel < Tuning.lookGate { return "tutorial.look" }
        if !state.moved { return "tutorial.move" }
        if state.hits < Tuning.tutorialHits { return "tutorial.shoot" }
        return "tutorial.peek"
    }
}
