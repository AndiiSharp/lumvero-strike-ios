import SwiftUI
import LumveroCore

struct MatchScreen: View {
    @Environment(ProfileStore.self) private var store
    @State private var driver: MatchDriver
    @State private var booted = false
    var tutorial: Bool
    var back: () -> Void

    init(mode: Mode, map: MapId, tutorial: Bool = false, demo: Bool = false, back: @escaping () -> Void) {
        self.tutorial = tutorial
        self.back = back
        let start = MatchDriver(mode: mode, map: map, seed: 1, primary: .leiste)
        start.demo = demo
        _driver = State(initialValue: start)
    }

    var body: some View {
        let settings = store.profile.settings
        let palette = PaletteId(rawValue: settings.palette) ?? .standard
        let tick = driver.sim.tick
        ZStack {
            MatchRenderer(
                driver: driver, fov: settings.fov, reduced: settings.reducedMotion,
                palette: palette, capture: LaunchRoute.capture
            )
            MatchHUD(
                driver: driver, tutorial: tutorial, subtitles: settings.subtitles,
                leftHand: settings.leftHand, curve: settings.curve, back: back
            )
            if driver.sim.phase == .intermission { wavePicker }
        }
        .accessibilityValue(Text("\(tick)"))
        .onAppear(perform: boot)
        .onReceive(NotificationCenter.default.publisher(for: .lumveroSim)) { note in
            if let paused = note.object as? Bool { driver.paused = paused }
        }
        .onChange(of: settings.haptics) { _, value in driver.allowHaptics = value }
        .onChange(of: settings.aimAssist) { _, value in driver.assistTier = value }
        .onChange(of: settings.gyro) { _, on in syncGyro(on) }
    }

    private var wavePicker: some View {
        VStack {
            Spacer()
            HStack {
                ForEach(UnlockTable.primaries(xp: store.profile.xp), id: \.self) { weapon in
                    Button(phrase(weapon.displayKey)) { _ = driver.sim.selectPrimary(weapon) }
                        .font(.caption.bold())
                        .padding(8)
                        .background(Palette.bone)
                        .foregroundStyle(Palette.ink)
                }
            }
            .padding(.bottom, 150)
        }
    }

    private func boot() {
        guard !booted else { return }
        booted = true
        let profile = store.profile
        let mode = driver.sim.config.mode
        let map = driver.sim.config.map
        let demo = driver.demo
        let started = MatchDriver(mode: mode, map: map, seed: profile.seed, primary: primary(profile))
        started.demo = demo
        started.allowHaptics = profile.settings.haptics
        started.assistTier = profile.settings.aimAssist
        driver = started
        driver.onEnd = record
        syncGyro(profile.settings.gyro)
    }

    private func primary(_ profile: ProfileSnapshot) -> WeaponId {
        WeaponId(rawValue: profile.presets.first?.primary ?? "") ?? .leiste
    }

    private func record(_ finished: MatchDriver) {
        store.update { profile in
            let kills = finished.sim.actors.first?.kills ?? 0
            profile.kills += kills
            profile.deaths += finished.deaths
            profile.plants += finished.plants
            profile.defuses += finished.defuses
            profile.xp += kills * Tuning.killXp
            profile.xp += finished.plants * Tuning.plantXp
            profile.xp += finished.defuses * Tuning.defuseXp
            if finished.sim.scoreNord > finished.sim.scoreSud || finished.sim.defendersWin {
                profile.wins += 1
                profile.xp += Tuning.winXp
            }
            let id = profile.presets[0].primary
            profile.weaponXp[id, default: 0] += kills * Tuning.killXp / max(Tuning.weaponXpDiv, 1)
        }
    }

    private func syncGyro(_ on: Bool) {
        driver.gyro?.stop()
        driver.gyro = nil
        guard on else { return }
        let feed = GyroFeed()
        feed.start()
        driver.gyro = feed
    }
}
