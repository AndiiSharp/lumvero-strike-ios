import SceneKit
import UIKit
import LumveroCore

enum SceneWorld {
    static func rebuild(_ scene: SCNScene, map: CompiledMap, camera: SCNNode) {
        camera.childNodes.forEach { $0.removeFromParentNode() }
        for child in scene.rootNode.childNodes where child.camera == nil && child.light == nil {
            child.removeFromParentNode()
        }
        for (index, prop) in map.props.enumerated() {
            scene.rootNode.addChildNode(box(prop, index: index))
        }
        camera.addChildNode(viewmodel())
    }

    static func sync(_ scene: SCNScene, camera: SCNNode, frame: SceneFrame) {
        hideDoors(scene, frame.sim)
        syncActors(scene, frame)
        syncGrenades(scene, frame.sim)
        place(camera, frame)
        sway(camera, frame)
    }

    private static func box(_ prop: PropBox, index: Int) -> SCNNode {
        let millimeter = CGFloat(1000)
        let width = CGFloat(max(prop.maxX - prop.minX, 20)) / millimeter
        let height = CGFloat(max(prop.maxZ - prop.minZ, 20)) / millimeter
        let length = CGFloat(max(prop.maxY - prop.minY, 20)) / millimeter
        let node = SCNNode(geometry: SCNBox(width: width, height: height, length: length, chamferRadius: 0))
        node.geometry?.firstMaterial?.lightingModel = .constant
        node.geometry?.firstMaterial?.diffuse.contents = ScenePalette.prop(prop.palette)
        node.position = SCNVector3(
            Float(prop.minX + prop.maxX) / 2000,
            Float(prop.minZ + prop.maxZ) / 2000,
            Float(prop.minY + prop.maxY) / 2000
        )
        if prop.role == .door {
            node.name = "door-\(prop.doorCell)"
        } else if prop.role == .pilaster {
            node.name = "detail"
        } else {
            node.name = "prop-\(index)"
        }
        return node
    }

    private static func hideDoors(_ scene: SCNScene, _ sim: MatchSim) {
        for prop in sim.map.props where prop.role == .door {
            let name = "door-\(prop.doorCell)"
            scene.rootNode.childNode(withName: name, recursively: false)?.isHidden = sim.openDoors.contains(prop.doorCell)
        }
    }

    private static func syncActors(_ scene: SCNScene, _ frame: SceneFrame) {
        for (index, actor) in frame.sim.actors.enumerated() {
            let name = "actor-\(index)"
            guard actor.alive, !actor.human else {
                scene.rootNode.childNode(withName: name, recursively: false)?.isHidden = true
                continue
            }
            let node = scene.rootNode.childNode(withName: name, recursively: false) ?? makeActor(scene, name, actor, frame.palette)
            node.isHidden = false
            node.position = SCNVector3(Float(actor.x) / 1000.0, Float(actor.feet + 800) / 1000.0, Float(actor.y) / 1000.0)
            let yaw = Float(actor.yaw) / Float(65536) * (Float.pi * 2)
            node.eulerAngles = SCNVector3(0, -yaw - Float.pi / 2, 0)
            node.scale = SCNVector3(1, bodyScale(actor), 1)
        }
    }

    private static func bodyScale(_ actor: Actor) -> Float {
        if actor.horde == .huscher { return 0.62 }
        if actor.horde == .waelzer { return 0.85 }
        if actor.crouch { return 0.68 }
        return 1
    }

    private static func makeActor(_ scene: SCNScene, _ name: String, _ actor: Actor, _ palette: PaletteId) -> SCNNode {
        let tint = actorColor(actor, palette)
        let body = SCNNode(geometry: SCNBox(width: 0.46, height: 1.6, length: 0.36, chamferRadius: 0))
        body.geometry?.firstMaterial?.lightingModel = .constant
        body.geometry?.firstMaterial?.diffuse.contents = tint
        body.name = name
        body.addChildNode(shell())
        body.addChildNode(mark(actor))
        body.addChildNode(blob())
        scene.rootNode.addChildNode(body)
        return body
    }

    private static func actorColor(_ actor: Actor, _ palette: PaletteId) -> UIColor {
        if actor.horde != nil { return ScenePalette.floor }
        if actor.dummy { return ScenePalette.floor }
        let rgb = actor.team == .nordlicht ? PaletteTable.nord(palette) : PaletteTable.sued(palette)
        return ScenePalette.ui(rgb)
    }

    private static func shell() -> SCNNode {
        let node = SCNNode(geometry: SCNBox(width: 0.52, height: 1.7, length: 0.42, chamferRadius: 0))
        node.geometry?.firstMaterial?.lightingModel = .constant
        node.geometry?.firstMaterial?.diffuse.contents = UIColor.black
        node.name = "outline"
        return node
    }

    private static func mark(_ actor: Actor) -> SCNNode {
        if actor.team == .suedwall && actor.horde == nil {
            let disc = SCNNode(geometry: SCNCylinder(radius: 0.12, height: 0.08))
            disc.geometry?.firstMaterial?.lightingModel = .constant
            disc.geometry?.firstMaterial?.diffuse.contents = ScenePalette.ink
            disc.position = SCNVector3(0, 0.45, 0.16)
            disc.eulerAngles = SCNVector3(Float.pi / 2, 0, 0)
            return disc
        }
        let wedge = SCNNode(geometry: SCNBox(width: 0.28, height: 0.08, length: 0.1, chamferRadius: 0))
        wedge.geometry?.firstMaterial?.lightingModel = .constant
        wedge.geometry?.firstMaterial?.diffuse.contents = ScenePalette.ink
        wedge.position = SCNVector3(0, 0.5, 0.16)
        wedge.eulerAngles = SCNVector3(0, 0, 0.4)
        return wedge
    }

    private static func blob() -> SCNNode {
        let node = SCNNode(geometry: SCNCylinder(radius: 0.34, height: 0.02))
        node.geometry?.firstMaterial?.lightingModel = .constant
        node.geometry?.firstMaterial?.diffuse.contents = UIColor(white: 0, alpha: 0.45)
        node.position = SCNVector3(0, -0.8, 0)
        node.name = "detail"
        return node
    }

    private static func syncGrenades(_ scene: SCNScene, _ sim: MatchSim) {
        for index in 0..<8 {
            let name = "grenade-\(index)"
            guard index < sim.grenades.count else {
                scene.rootNode.childNode(withName: name, recursively: false)?.isHidden = true
                continue
            }
            let node = scene.rootNode.childNode(withName: name, recursively: false) ?? grenadeNode(scene, name)
            let grenade = sim.grenades[index]
            node.isHidden = false
            node.position = SCNVector3(Float(grenade.x) / 1000.0, Float(grenade.z) / 1000.0, Float(grenade.y) / 1000.0)
        }
    }

    private static func grenadeNode(_ scene: SCNScene, _ name: String) -> SCNNode {
        let node = SCNNode(geometry: SCNSphere(radius: 0.1))
        node.geometry?.firstMaterial?.lightingModel = .constant
        node.geometry?.firstMaterial?.diffuse.contents = ScenePalette.crate
        node.name = name
        scene.rootNode.addChildNode(node)
        return node
    }

    private static func place(_ camera: SCNNode, _ frame: SceneFrame) {
        guard let player = frame.sim.actors.first, player.alive else { return }
        let eye = EyeOrigin(actor: player)
        camera.position = SCNVector3(Float(eye.x) / 1000.0, Float(eye.z) / 1000.0, Float(eye.y) / 1000.0)
        let yaw = Float(player.yaw) / Float(65536) * (Float.pi * 2)
        let pitch = Float(player.pitch) / Float(65536) * (Float.pi * 2)
        camera.eulerAngles = SCNVector3(-pitch, -yaw - Float.pi / 2, 0)
        camera.camera?.fieldOfView = CGFloat(frame.fov)
    }

    private static func sway(_ camera: SCNNode, _ frame: SceneFrame) {
        guard let gun = camera.childNode(withName: "viewmodel", recursively: false) else { return }
        let shift: Float = frame.reduced ? 0 : sin(Float(frame.sim.tick) / 18.0) * 0.008
        gun.position = SCNVector3(0.16 + shift, -0.2, -0.48)
        gun.childNode(withName: "muzzle", recursively: false)?.isHidden = frame.muzzle == 0
    }

    private static func viewmodel() -> SCNNode {
        let gun = SCNNode(geometry: SCNBox(width: 0.07, height: 0.09, length: 0.46, chamferRadius: 0))
        gun.geometry?.firstMaterial?.lightingModel = .constant
        gun.geometry?.firstMaterial?.diffuse.contents = ScenePalette.floor
        gun.name = "viewmodel"
        gun.position = SCNVector3(0.16, -0.2, -0.48)
        let flash = SCNNode(geometry: SCNBox(width: 0.04, height: 0.04, length: 0.08, chamferRadius: 0))
        flash.geometry?.firstMaterial?.lightingModel = .constant
        flash.geometry?.firstMaterial?.diffuse.contents = ScenePalette.crate
        flash.position = SCNVector3(0, 0.02, -0.28)
        flash.name = "muzzle"
        flash.isHidden = true
        gun.addChildNode(flash)
        return gun
    }
}
