import SwiftUI
import SceneKit
import QuartzCore
import UIKit
import LumveroCore

/// Spec 7. SceneKit reads snapshots. The player has no SCNPhysicsBody.
struct MatchRenderer: UIViewRepresentable {
    var driver: MatchDriver
    var fov: Int
    var reduced: Bool
    var palette: PaletteId
    var capture: Bool

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> SCNView {
        let view = SCNView()
        view.scene = context.coordinator.scene
        view.backgroundColor = ScenePalette.ink
        view.antialiasingMode = .multisampling2X
        view.rendersContinuously = true
        view.autoenablesDefaultLighting = false
        context.coordinator.adopt(driver, fov: fov, reduced: reduced, palette: palette, capture: capture)
        context.coordinator.host = view
        let link = CADisplayLink(target: context.coordinator, selector: #selector(Coordinator.frame))
        link.preferredFrameRateRange = CAFrameRateRange(minimum: 30, maximum: 60, preferred: 60)
        link.add(to: .main, forMode: .common)
        context.coordinator.link = link
        return view
    }

    func updateUIView(_ view: SCNView, context: Context) {
        context.coordinator.adopt(driver, fov: fov, reduced: reduced, palette: palette, capture: capture)
        context.coordinator.host = view
    }

    static func dismantleUIView(_ uiView: SCNView, coordinator: Coordinator) {
        coordinator.link?.invalidate()
        coordinator.tones.stop()
    }

    @MainActor
    final class Coordinator: NSObject {
        let scene = SCNScene()
        let camera = SCNNode()
        let tones = ToneEngine()
        var driver: MatchDriver?
        var fov = Tuning.fovDefault
        var reduced = false
        var palette = PaletteId.standard
        var capture = false
        var link: CADisplayLink?
        var built: MapId?
        var dumped = false
        var muzzle = 0
        weak var host: SCNView?

        override init() {
            super.init()
            camera.camera = SCNCamera()
            camera.camera?.fieldOfView = 78
            camera.camera?.zNear = 0.05
            camera.camera?.zFar = 80
            scene.rootNode.addChildNode(camera)
            let ambient = SCNNode()
            ambient.light = SCNLight()
            ambient.light?.type = .ambient
            ambient.light?.intensity = 800
            scene.rootNode.addChildNode(ambient)
        }

        func adopt(_ driver: MatchDriver, fov: Int, reduced: Bool, palette: PaletteId, capture: Bool) {
            self.driver = driver
            self.fov = fov
            self.reduced = reduced
            self.palette = palette
            self.capture = capture
        }

        @objc nonisolated func frame() {
            MainActor.assumeIsolated { step() }
        }

        func step() {
            guard let driver else { return }
            driver.tick()
            ensureWorld(driver.sim.map)
            noteShot(driver.sim)
            let frame = SceneFrame(sim: driver.sim, fov: fov, reduced: reduced, palette: palette, muzzle: muzzle)
            SceneWorld.sync(scene, camera: camera, frame: frame)
            if muzzle > 0 { muzzle -= 1 }
            captureIfNeeded(driver)
            hideDetailsIfHot()
        }

        func ensureWorld(_ map: CompiledMap) {
            guard built != map.id else { return }
            SceneWorld.rebuild(scene, map: map, camera: camera)
            built = map.id
        }

        func noteShot(_ sim: MatchSim) {
            let fired = sim.events.contains { event in
                if case .fired(let who) = event { return who == 0 }
                return false
            }
            guard fired, let actor = sim.actors.first else { return }
            let klass = WeaponTable.stats(actor.weapons[actor.slot]).klass
            tones.play(ToneTable.weapon(klass).key)
            muzzle = 3
        }

        func captureIfNeeded(_ driver: MatchDriver) {
            guard capture, !dumped, driver.sim.tick >= 360, let host else { return }
            dumped = true
            guard let data = host.snapshot().pngData() else { return }
            guard let folder = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else { return }
            try? data.write(to: folder.appendingPathComponent("frame.png"))
        }

        func hideDetailsIfHot() {
            let thermal = ProcessInfo.processInfo.thermalState
            let hide = thermal == .serious || thermal == .critical
            scene.rootNode.enumerateChildNodes { node, _ in
                if node.name == "detail" || node.name == "outline" { node.isHidden = hide }
            }
        }
    }
}
