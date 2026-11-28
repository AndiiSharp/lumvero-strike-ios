import Foundation
// swiftlint:disable function_parameter_count line_length

/// Spec 6.13–6.21. One row per invented weapon. No copied damage table.
public struct WeaponStats: Sendable, Equatable {
    public var id: WeaponId
    public var klass: WeaponClass
    public var damage: Int
    public var interval: Int
    public var mag: Int
    public var reserve: Int
    public var reload: Int
    public var adsTicks: Int
    public var hipSpread: Int32
    public var adsSpread: Int32
    public var recoilV: Int32
    public var recoilL: Int32
    public var firstNum: Int
    public var firstDen: Int
    public var recover: Int32
    public var fallStart: Int32
    public var fallEnd: Int32
    public var fallMinBps: Int
    public var pellets: Int
    public var shell: Int
    public var noise: Int32
    public var range: Int32
    public var fuse: Int
    public var blast: Int32
    public var edge: Int
    public var length: Int32
    public var caliberKey: String

    public var projectile: Bool {
        klass == .frag || klass == .flash || klass == .smoke
    }
}

public enum WeaponTable {
    public static let all: [WeaponStats] = [
        row(.kante, .knife, 55, 28, 0, 0, 0, 8, 0, 0, 0, 0, 1, 1, 1, 0, 0, 0, 1, 0, 0, 1700, 0, 0, 0, 700, ""),
        row(.zunder, .pistol, 28, 14, 12, 48, 78, 10, 420, 80, 280, 90, 8, 10, 36, 18000, 40000, 70, 1, 0, 9000, 50000, 0, 0, 0, 280, "9x19"),
        row(.raspel, .smg, 16, 4, 30, 90, 96, 12, 520, 180, 160, 140, 7, 10, 20, 12000, 30000, 55, 1, 0, 14000, 45000, 0, 0, 0, 520, "9x19"),
        row(.taktelle, .smg, 19, 5, 24, 72, 90, 11, 400, 120, 190, 70, 65, 100, 24, 14000, 32000, 60, 1, 0, 12000, 48000, 0, 0, 0, 480, "9x19"),
        row(.leiste, .rifle, 22, 6, 30, 90, 108, 14, 300, 60, 210, 80, 1, 2, 26, 20000, 45000, 75, 1, 0, 16000, 70000, 0, 0, 0, 640, "5.56"),
        row(.grat, .rifle, 18, 5, 36, 108, 120, 16, 360, 90, 240, 150, 3, 5, 30, 16000, 38000, 65, 1, 0, 17000, 60000, 0, 0, 0, 660, "5.56"),
        row(.saeule, .rifle, 27, 8, 24, 72, 114, 18, 260, 40, 320, 50, 45, 100, 40, 24000, 50000, 80, 1, 0, 15000, 75000, 0, 0, 0, 720, "5.56"),
        row(.lot, .dmr, 41, 18, 10, 40, 126, 20, 200, 15, 520, 40, 1, 1, 65, 30000, 70000, 90, 1, 0, 20000, 90000, 0, 0, 0, 780, "7.62"),
        row(.keil, .shotgun, 9, 42, 6, 24, 36, 16, 900, 620, 700, 0, 1, 1, 90, 8000, 18000, 40, 8, 36, 8000, 22000, 0, 0, 0, 600, "12"),
        row(.wurfkern, .frag, 90, 40, 1, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 1, 100, 1, 0, 18000, 0, 90, 4500, 12, 240, ""),
        row(.blitzkapsel, .flash, 0, 40, 1, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 1, 100, 1, 0, 16000, 0, 70, 8000, 0, 220, ""),
        row(.nebelmarke, .smoke, 0, 40, 1, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 0, 1, 100, 1, 0, 8000, 0, 50, 3500, 0, 240, "")
    ]

    public static func stats(_ id: WeaponId) -> WeaponStats {
        all.first { $0.id == id } ?? all[4]
    }

    public static func with(_ base: WeaponStats, attachments: [AttachmentId]) -> WeaponStats {
        var copy = base
        for item in attachments {
            switch item {
            case .daempfer:
                copy.noise = copy.noise * 60 / 100
            case .stuetze:
                copy.recoilV = copy.recoilV * 80 / 100
            case .glas:
                copy.adsTicks = max(4, copy.adsTicks * 70 / 100)
            case .kasten:
                if copy.mag > 1 {
                    copy.mag = copy.mag * 120 / 100
                }
            }
        }
        return copy
    }
}

private func row(
    _ id: WeaponId,
    _ klass: WeaponClass,
    _ damage: Int,
    _ interval: Int,
    _ mag: Int,
    _ reserve: Int,
    _ reload: Int,
    _ ads: Int,
    _ hip: Int32,
    _ adsSpread: Int32,
    _ recoilV: Int32,
    _ recoilL: Int32,
    _ firstNum: Int,
    _ firstDen: Int,
    _ recover: Int32,
    _ fallStart: Int32,
    _ fallEnd: Int32,
    _ fallMin: Int,
    _ pellets: Int,
    _ shell: Int,
    _ noise: Int32,
    _ range: Int32,
    _ fuse: Int,
    _ blast: Int32,
    _ edge: Int,
    _ length: Int32,
    _ caliber: String
) -> WeaponStats {
    WeaponStats(
        id: id, klass: klass, damage: damage, interval: interval, mag: mag,
        reserve: reserve, reload: reload, adsTicks: ads, hipSpread: hip,
        adsSpread: adsSpread, recoilV: recoilV, recoilL: recoilL,
        firstNum: firstNum, firstDen: firstDen, recover: recover,
        fallStart: fallStart, fallEnd: fallEnd, fallMinBps: fallMin * 100,
        pellets: pellets, shell: shell, noise: noise, range: range, fuse: fuse,
        blast: blast, edge: edge, length: length, caliberKey: caliber
    )
}
