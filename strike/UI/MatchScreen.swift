import SwiftUI
import LumveroCore

@MainActor
@Observable
final class MatchDriver {
    var sim: MatchSim
    var input: PlayerInput
    var paused = false
    let mirror: Bool

    init(mode: Mode, map: MapId, seed: UInt64, primary: WeaponId, mirror: Bool) {
        sim = MatchSim(MatchConfig(mode: mode, map: map, seed: seed, human: true, primary: primary))
        input = PlayerInput(
            moveX: 0, moveY: 0, lookYaw: 0, lookPitch: 0, fire: false, ads: false,
            crouch: false, reload: false, use: false, lean: 0, slot: 0
        )
        self.mirror = mirror
    }

    func tick() {
        guard !paused, !sim.ended else { return }
        sim.step(input)
        input.lookYaw = 0
        input.lookPitch = 0
        input.fire = false
        input.lean = 0
    }

    var hot: Bool { sim.reticleHot(0) }
}

struct MatchScreen: View {
    @Environment(ProfileStore.self) private var store
    @State private var driver: MatchDriver
    @State private var lookAccum: CGSize = .zero
    var tutorial: Bool
    var back: () -> Void

    init(mode: Mode, map: MapId, tutorial: Bool = false, back: @escaping () -> Void) {
        self.tutorial = tutorial
        self.back = back
        let seed = UInt64(1)
        _driver = State(initialValue: MatchDriver(
            mode: mode, map: map, seed: seed, primary: .leiste, mirror: false
        ))
    }

    var body: some View {
        let actor = driver.sim.actors.first
        ZStack {
            MatchRenderer(driver: driver, reduced: store.profile.settings.reducedMotion)
            Color.clear
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            driver.input.lookYaw += Int32(value.translation.width - lookAccum.width) * 8
                            driver.input.lookPitch += Int32(lookAccum.height - value.translation.height) * 8
                            lookAccum = value.translation
                        }
                        .onEnded { _ in lookAccum = .zero }
                )
            VStack {
                HStack {
                    Button(phrase("common.back"), action: back).foregroundStyle(Palette.bone)
                    Spacer()
                    Text(phaseText).foregroundStyle(Palette.bone).monospacedDigit()
                        .padding(.horizontal, 10)
                        .background(Color.black.opacity(0.35))
                    Spacer()
                    Text("\(actor?.health ?? 0)")
                        .font(.title2.bold())
                        .foregroundStyle(Palette.bone)
                }
                .padding(.horizontal, 16)
                .padding(.top, 8)
                Spacer()
                if tutorial && !driver.sim.tutorial.done {
                    Text(phrase("tutorial.hint")).foregroundStyle(Palette.bone)
                    Button(phrase("tutorial.skip")) { driver.sim.tutorial.skipped = true }
                        .foregroundStyle(Palette.hazard)
                }
                controls
            }
            .allowsHitTesting(true)
        }
        .onReceive(NotificationCenter.default.publisher(for: .lumveroPause)) { _ in
            driver.paused = true
        }
        .onAppear {
            driver = MatchDriver(
                mode: driver.sim.config.mode,
                map: driver.sim.config.map,
                seed: store.profile.seed,
                primary: WeaponId(rawValue: store.profile.presets[0].primary) ?? .leiste,
                mirror: store.profile.settings.leftHand
            )
        }
    }

    private var phaseText: String {
        switch driver.sim.phase {
        case .freeze: return phrase("match.freeze")
        case .live: return phrase("match.live")
        case .resolve: return phrase("match.resolve")
        case .intermission: return phrase("match.intermission")
        }
    }

    private var controls: some View {
        HStack {
            if driver.mirror { lookPad; Spacer(); stick } else { stick; Spacer(); lookPad }
        }
        .padding(12)
    }

    private var stick: some View {
        StickPad { x, y in
            driver.input.moveX = x
            driver.input.moveY = y
        }
    }

    private var lookPad: some View {
        LookPad(showFire: driver.hot) { yaw, pitch, lean in
            driver.input.lookYaw += yaw
            driver.input.lookPitch += pitch
            if lean != 0 { driver.input.lean = lean }
        } fire: {
            driver.input.fire = true
        }
    }
}
