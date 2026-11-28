import GameController
import LumveroCore

/// Spec 5. A connected controller feeds the same input as the thumbs. No controller leaves touch alone.
final class ControllerFeed {
    private var wasA = false
    private var wasB = false
    private var wasY = false

    func apply(_ input: inout PlayerInput, fire: inout Bool, use: inout Bool) -> Bool {
        guard let pad = GCController.current?.extendedGamepad else { return false }
        input.moveX = axis(pad.leftThumbstick.xAxis.value)
        input.moveY = axis(pad.leftThumbstick.yAxis.value)
        input.lookYaw += axis(pad.rightThumbstick.xAxis.value, scale: 700)
        input.lookPitch += axis(-pad.rightThumbstick.yAxis.value, scale: 500)
        fire = pad.rightTrigger.value > 0.45
        input.ads = pad.leftTrigger.value > 0.45
        use = pad.buttonX.isPressed
        if pad.leftShoulder.isPressed { input.crouch = true }
        let pressedA = pad.buttonA.isPressed
        if pressedA && !wasA { input.crouch.toggle() }
        wasA = pressedA
        let pressedB = pad.buttonB.isPressed
        if pressedB && !wasB { input.reload = true }
        wasB = pressedB
        let pressedY = pad.buttonY.isPressed
        let slot = pressedY && !wasY
        wasY = pressedY
        return slot
    }

    private func axis(_ value: Float, scale: Float = 1000) -> Int32 {
        Int32(max(-1000, min(1000, value * scale)))
    }
}
