import Foundation
import LumveroCore

/// Launch arguments for the simulator pass. One token, so it is not eaten as a default.
/// `lumvero-route=screen=match,mode=gefecht,map=kernhof,demo=1,dump=1`
enum LaunchRoute {
    static var fields: [String: String] {
        guard let raw = CommandLine.arguments.first(where: { $0.hasPrefix("lumvero-route=") }) else { return [:] }
        let body = raw.dropFirst("lumvero-route=".count)
        var parsed: [String: String] = [:]
        for piece in body.split(separator: ",") {
            let bits = piece.split(separator: "=", maxSplits: 1)
            guard bits.count == 2 else { continue }
            parsed[String(bits[0])] = String(bits[1])
        }
        return parsed
    }

    static var capture: Bool { fields["dump"] == "1" }

    static func screen() -> AppScreen {
        let parsed = fields
        switch parsed["screen"] {
        case "loadout": return .loadout
        case "profile": return .profile
        case "settings": return .settings
        case "about": return .about
        case "tutorial": return .tutorial
        case "match":
            let mode = Mode(rawValue: parsed["mode"] ?? "") ?? .gefecht
            let map = MapId(rawValue: parsed["map"] ?? "") ?? .kernhof
            return .match(mode, map, parsed["demo"] == "1")
        default:
            return .home
        }
    }
}
