import UIKit
import LumveroCore

enum ScenePalette {
    /// [ASSUMPTION] Walls sit above the ink background so a lane reads on a phone.
    static let wall = color(54, 58, 66)
    static let floor = color(232, 228, 218)
    static let crate = color(226, 87, 30)
    static let ink = color(16, 17, 20)

    static func prop(_ palette: Int) -> UIColor {
        switch palette {
        case 0: return wall
        case 2: return crate
        default: return floor
        }
    }

    static func ui(_ rgb: RGB, alpha: CGFloat = 1) -> UIColor {
        color(rgb.r, rgb.g, rgb.b, alpha)
    }

    private static func color(_ red: Int, _ green: Int, _ blue: Int, _ alpha: CGFloat = 1) -> UIColor {
        let scale = CGFloat(255)
        return UIColor(red: CGFloat(red) / scale, green: CGFloat(green) / scale, blue: CGFloat(blue) / scale, alpha: alpha)
    }
}

struct SceneFrame {
    var sim: MatchSim
    var fov: Int
    var reduced: Bool
    var palette: PaletteId
    var muzzle: Int
}
