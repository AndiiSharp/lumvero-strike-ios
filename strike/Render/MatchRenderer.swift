import SwiftUI
import SceneKit
import QuartzCore
import LumveroCore

/// Spec 7. SceneKit reads snapshots. The player has no SCNPhysicsBody.
struct MatchRenderer: UIViewRepresentable {
    var driver: MatchDriver
    var reduced: Bool

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> SCNView {
        let view = SCNView()
        view.scene = context.coordinator.scene
        view.backgroundColor = UIColor(red: 16 / 255, green: 17 / 255, blue: 20 / 255, alpha: 1)
        view.antialiasingMode = .multisampling2X
        view.rendersContinuously = true
        context.coordinator.driver = driver
        context.coordinator.build(map: driver.sim.map)
        let link = CADisplayLink(target: context.coordinator, selector: #selector(Coordinator.frame))
        link.preferredFrameRateRange = CAFrameRateRange(minimum: 30, maximum: 60, preferred: 60)
        link.add(to: .main, forMode: .common)
        context.coordinator.link = link
        context.coordinator.host = view
        return view
    }

    func updateUIView(_ view: SCNView, context: Context) {
        context.coordinator.driver = driver
        context.coordinator.sim = driver.sim
        context.coordinator.reduced = reduced
        context.coordinator.syncActors()
        let thermal = ProcessInfo.processInfo.thermalState
        let drop = thermal == .serious || thermal == .critical
        context.coordinator.setDetailsHidden(drop || reduced)
    }

    static func dismantleUIView(_ uiView: SCNView, coordinator: Coordinator) {
        coordinator.link?.invalidate()
    }

    final class Coordinator: NSObject {
        let scene = SCNScene()
        var driver: MatchDriver?
        var sim: MatchSim?
        var reduced = false
        var link: CADisplayLink?
        weak var host: SCNView?
        private let tones = ToneEngine()
        private let camera = SCNNode()

        override init() {
            super.init()
            camera.camera = SCNCamera()
            camera.camera?.fieldOfView = 78
            camera.camera?.zNear = 0.05
            camera.camera?.zFar = 80
            scene.rootNode.addChildNode(camera)
            scene.background.contents = UIColor(red: 0.28, green: 0.34, blue: 0.42, alpha: 1)
            scene.fogStartDistance = 12
            scene.fogEndDistance = 36
            scene.fogColor = UIColor(red: 0.36, green: 0.41, blue: 0.46, alpha: 1)
            let ambient = SCNNode()
            ambient.light = SCNLight()
            ambient.light?.type = .ambient
            ambient.light?.color = UIColor(white: 0.35, alpha: 1)
            ambient.light?.intensity = 500
            scene.rootNode.addChildNode(ambient)
            let sun = SCNNode()
            sun.light = SCNLight()
            sun.light?.type = .directional
            sun.light?.intensity = 900
            sun.light?.castsShadow = true
            sun.eulerAngles = SCNVector3(-0.9, 0.4, 0)
            scene.rootNode.addChildNode(sun)
            camera.addChildNode(makeViewmodel())
        }

        @objc func frame() {
            MainActor.assumeIsolated {
                driver?.tick()
                sim = driver?.sim
                if sim?.events.contains(where: { if case .fired = $0 { return true }; return false }) == true {
                    tones.play("rifle")
                }
                syncActors()
            }
        }

        func build(map: CompiledMap) {
            for prop in map.props where prop.role != .pilaster || true {
                let node = SCNNode(geometry: SCNBox(
                    width: CGFloat(prop.maxX - prop.minX) / 1000,
                    height: CGFloat(prop.maxZ - prop.minZ) / 1000,
                    length: CGFloat(prop.maxY - prop.minY) / 1000,
                    chamferRadius: 0
                ))
                node.geometry?.firstMaterial?.lightingModel = .lambert
                node.geometry?.firstMaterial?.diffuse.contents = ArenaArt.image(prop.role == .wall ? .wall : (prop.role == .crate || prop.role == .low ? .crate : .floor))
                node.geometry?.firstMaterial?.locksAmbientWithDiffuse = true
                node.position = SCNVector3(
                    Float(prop.minX + prop.maxX) / 2000,
                    Float(prop.minZ + prop.maxZ) / 2000,
                    Float(prop.minY + prop.maxY) / 2000
                )
                node.name = prop.role == .pilaster ? "detail" : "world"
                scene.rootNode.addChildNode(node)
            }
        }

        func syncActors() {
            guard let sim else { return }
            for (index, actor) in sim.actors.enumerated() where actor.alive {
                let name = "actor-\(index)"
                let node = scene.rootNode.childNode(withName: name, recursively: false) ?? makeActor(name, actor)
                node.position = SCNVector3(Float(actor.x) / 1000, Float(actor.feet) / 1000, Float(actor.y) / 1000)
                node.eulerAngles = SCNVector3(0, Float(actor.yaw) / 65536 * -.pi * 2, 0)
                node.isHidden = false
            }
            if let player = sim.actors.first, player.alive {
                let eye = player.crouch ? Tuning.crouchEye : Tuning.standEye
                camera.position = SCNVector3(Float(player.x) / 1000, Float(player.feet + eye) / 1000, Float(player.y) / 1000)
                camera.eulerAngles = SCNVector3(Float(player.pitch) / 65536 * .pi * -2, Float(player.yaw) / 65536 * .pi * -2, 0)
                camera.camera?.fieldOfView = 78
            }
        }

        func setDetailsHidden(_ hidden: Bool) {
            scene.rootNode.childNodes.filter { $0.name == "detail" || $0.name == "outline" }.forEach { $0.isHidden = hidden }
        }

        private func makeActor(_ name: String, _ actor: Actor) -> SCNNode {
            let root = SCNNode()
            root.name = name
            let tint = actor.team == .nordlicht
                ? UIColor(red: 76 / 255, green: 127 / 255, blue: 168 / 255, alpha: 1)
                : UIColor(red: 226 / 255, green: 87 / 255, blue: 30 / 255, alpha: 1)
            func part(_ w: CGFloat, _ h: CGFloat, _ d: CGFloat, _ x: Float, _ y: Float, _ z: Float, _ color: UIColor) -> SCNNode {
                let node = SCNNode(geometry: SCNBox(width: w, height: h, length: d, chamferRadius: 0.02))
                node.geometry?.firstMaterial?.lightingModel = .lambert
                node.geometry?.firstMaterial?.diffuse.contents = color
                node.position = SCNVector3(x, y, z)
                root.addChildNode(node)
                return node
            }
            part(0.16, 0.8, 0.16, -0.1, 0.4, 0, tint)
            part(0.16, 0.8, 0.16, 0.1, 0.4, 0, tint)
            part(0.42, 0.55, 0.24, 0, 1.05, 0, tint)
            part(0.22, 0.24, 0.22, 0, 1.45, 0, UIColor(red: 0.77, green: 0.62, blue: 0.48, alpha: 1))
            part(0.26, 0.12, 0.26, 0, 1.58, 0, tint)
            part(0.12, 0.46, 0.12, -0.28, 1.1, 0, tint)
            part(0.12, 0.46, 0.12, 0.28, 1.05, 0.1, tint)
            part(0.08, 0.08, 0.46, 0.18, 1.05, 0.25, UIColor.darkGray)
            let blob = SCNNode(geometry: SCNCylinder(radius: 0.38, height: 0.02))
            blob.geometry?.firstMaterial?.lightingModel = .constant
            blob.geometry?.firstMaterial?.diffuse.contents = UIColor(white: 0, alpha: 0.45)
            blob.position = SCNVector3(0, 0.02, 0)
            blob.name = "detail"
            root.addChildNode(blob)
            scene.rootNode.addChildNode(root)
            return root
        }

        private func makeViewmodel() -> SCNNode {
            let root = SCNNode()
            root.position = SCNVector3(0.2, -0.18, -0.55)
            func bit(_ w: CGFloat, _ h: CGFloat, _ d: CGFloat, _ x: Float, _ y: Float, _ z: Float) {
                let node = SCNNode(geometry: SCNBox(width: w, height: h, length: d, chamferRadius: 0.01))
                node.geometry?.firstMaterial?.lightingModel = .lambert
                node.geometry?.firstMaterial?.diffuse.contents = UIColor(white: 0.22, alpha: 1)
                node.position = SCNVector3(x, y, z)
                root.addChildNode(node)
            }
            bit(0.06, 0.08, 0.42, 0, 0, 0)
            bit(0.05, 0.12, 0.08, 0, -0.08, 0.05)
            bit(0.02, 0.04, 0.16, 0, 0.05, -0.12)
            return root
        }

    }
}

private enum ArenaArt {
    enum Kind { case wall, floor, crate }
    static func image(_ kind: Kind) -> UIImage {
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: 128, height: 128))
        return renderer.image { ctx in
            let base: UIColor
            switch kind {
            case .wall: base = UIColor(red: 0.23, green: 0.25, blue: 0.28, alpha: 1)
            case .floor: base = UIColor(red: 0.66, green: 0.63, blue: 0.58, alpha: 1)
            case .crate: base = UIColor(red: 0.45, green: 0.32, blue: 0.2, alpha: 1)
            }
            base.setFill()
            ctx.fill(CGRect(x: 0, y: 0, width: 128, height: 128))
            UIColor(white: 0, alpha: 0.25).setStroke()
            let path = UIBezierPath()
            path.lineWidth = 2
            for step in stride(from: 0, through: 128, by: 32) {
                path.move(to: CGPoint(x: step, y: 0))
                path.addLine(to: CGPoint(x: step, y: 128))
                path.move(to: CGPoint(x: 0, y: CGFloat(step)))
                path.addLine(to: CGPoint(x: 128, y: CGFloat(step)))
            }
            path.stroke()
        }
    }
}
