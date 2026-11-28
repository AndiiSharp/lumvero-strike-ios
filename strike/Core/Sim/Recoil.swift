import Foundation

/// Spec 6.14. Vertical rise, alternating lateral sign, reset after the idle window.
public struct Recoil: Sendable, Equatable, Codable {
    public var pitch: Int32
    public var yaw: Int32
    public var index: Int
    public var idle: Int

    public init() {
        pitch = 0
        yaw = 0
        index = 0
        idle = 0
    }

    public mutating func fired(_ stats: WeaponStats) {
        let den = max(stats.firstDen, 1)
        let num = index == 0 ? stats.firstNum : den
        pitch += stats.recoilV * Int32(num) / Int32(den)
        let sign: Int32 = index % 2 == 0 ? 1 : -1
        yaw += sign * stats.recoilL * Int32(num) / Int32(den)
        index += 1
        idle = 0
    }

    public mutating func recover(_ stats: WeaponStats) {
        idle += 1
        if idle >= Tuning.recoilIdle { index = 0 }
        pitch = approach(pitch, stats.recover)
        yaw = approach(yaw, stats.recover)
    }

    private func approach(_ value: Int32, _ step: Int32) -> Int32 {
        if value > 0 { return max(0, value - step) }
        if value < 0 { return min(0, value + step) }
        return 0
    }
}
