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
            scene.lightingEnvironment.intensity = 1
            let ambient = SCNNode()
            ambient.light = SCNLight()
            ambient.light?.type = .ambient
            ambient.light?.intensity = 700
            scene.rootNode.addChildNode(ambient)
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
                node.geometry?.firstMaterial?.lightingModel = .constant
                node.geometry?.firstMaterial?.diffuse.contents = color(prop.palette)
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
                node.position = SCNVector3(Float(actor.x) / 1000, Float(actor.feet + 800) / 1000, Float(actor.y) / 1000)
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
            let body = SCNNode(geometry: SCNBox(width: 0.5, height: 1.6, length: 0.4, chamferRadius: 0))
            body.geometry?.firstMaterial?.lightingModel = .constant
            body.geometry?.firstMaterial?.diffuse.contents = actor.team == .nordlicht
                ? UIColor(red: 76 / 255, green: 127 / 255, blue: 168 / 255, alpha: 1)
                : UIColor(red: 226 / 255, green: 87 / 255, blue: 30 / 255, alpha: 1)
            body.name = name
            let shell = SCNNode(geometry: SCNBox(width: 0.56, height: 1.7, length: 0.46, chamferRadius: 0))
            shell.geometry?.firstMaterial?.lightingModel = .constant
            shell.geometry?.firstMaterial?.diffuse.contents = UIColor.black
            shell.name = "outline"
            body.addChildNode(shell)
            let blob = SCNNode(geometry: SCNCylinder(radius: 0.35, height: 0.02))
            blob.geometry?.firstMaterial?.lightingModel = .constant
            blob.geometry?.firstMaterial?.diffuse.contents = UIColor(white: 0, alpha: 0.45)
            blob.position = SCNVector3(0, -0.8, 0)
            blob.name = "detail"
            body.addChildNode(blob)
            scene.rootNode.addChildNode(body)
            return body
        }

        private func color(_ palette: Int) -> UIColor {
            switch palette {
            case 0: return UIColor(red: 16 / 255, green: 17 / 255, blue: 20 / 255, alpha: 1)
            case 2: return UIColor(red: 226 / 255, green: 87 / 255, blue: 30 / 255, alpha: 1)
            default: return UIColor(red: 232 / 255, green: 228 / 255, blue: 218 / 255, alpha: 1)
            }
        }
    }
}
