import CoreMotion
import Foundation
import os

private struct GyroSample {
    var yaw: Int32 = 0
    var pitch: Int32 = 0
    var lastYaw: Double?
    var lastPitch: Double?
}

/// Spec 14.3. Device yaw and pitch add to look. The feed never sets fire.
final class GyroFeed: @unchecked Sendable {
    private let motion = CMMotionManager()
    private let pending = OSAllocatedUnfairLock(initialState: GyroSample())

    func start() {
        guard motion.isDeviceMotionAvailable, !motion.isDeviceMotionActive else { return }
        motion.deviceMotionUpdateInterval = 1.0 / 60.0
        let box = pending
        motion.startDeviceMotionUpdates(to: .main) { data, _ in
            guard let data else { return }
            let yaw = data.attitude.yaw
            let pitch = data.attitude.pitch
            box.withLock { sample in
                if let lastYaw = sample.lastYaw, let lastPitch = sample.lastPitch {
                    sample.yaw += GyroFeed.units(yaw - lastYaw)
                    sample.pitch += GyroFeed.units(pitch - lastPitch)
                }
                sample.lastYaw = yaw
                sample.lastPitch = pitch
            }
        }
    }

    func stop() {
        motion.stopDeviceMotionUpdates()
    }

    func consume() -> (yaw: Int32, pitch: Int32) {
        pending.withLock { sample in
            let value = (sample.yaw, sample.pitch)
            sample.yaw = 0
            sample.pitch = 0
            return value
        }
    }

    private static func units(_ radians: Double) -> Int32 {
        Int32(radians / (2 * Double.pi) * 65536.0)
    }
}
