import SwiftUI
import LumveroCore

/// Spec 5. Left stick, right drag, fire only inside the reticle cone.
struct StickPad: View {
    var changed: (Int32, Int32) -> Void

    var body: some View {
        Circle()
            .stroke(Palette.bone.opacity(0.85), lineWidth: 2)
            .background(Circle().fill(Palette.ink.opacity(0.35)))
            .frame(width: 112, height: 112)
            .contentShape(Circle())
            .gesture(drag)
            .accessibilityIdentifier("control.stick")
            .accessibilityLabel(phrase("control.stick"))
    }

    private var drag: some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { value in
                let dx = value.location.x - value.startLocation.x
                let dy = value.startLocation.y - value.location.y
                changed(clampStick(dx), clampStick(dy))
            }
            .onEnded { _ in changed(0, 0) }
    }
}

struct LookPad: View {
    var showFire: Bool
    var curve: String
    var stationary: Bool
    var drag: (Int32, Int32, Int32) -> Void
    var fireDown: (Bool) -> Void
    @State private var last: CGPoint?
    @State private var peek: CGFloat = 0

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            RoundedRectangle(cornerRadius: 12)
                .fill(Palette.bone.opacity(0.12))
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(Palette.bone.opacity(0.35), lineWidth: 1))
                .frame(width: 168, height: 124)
                .gesture(look)
            if showFire { fireButton }
        }
        .accessibilityIdentifier("control.look")
        .accessibilityLabel(phrase("control.look"))
    }

    private var fireButton: some View {
        Text(phrase("control.fire"))
            .font(.headline.bold())
            .frame(width: 92, height: 56)
            .background(Palette.hazard)
            .foregroundStyle(Palette.ink)
            .clipShape(RoundedRectangle(cornerRadius: 8))
            .padding(6)
            .gesture(fireHold)
            .accessibilityIdentifier("control.fire")
    }

    private var fireHold: some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { _ in fireDown(true) }
            .onEnded { _ in fireDown(false) }
    }

    private var look: some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { value in
                let previous = last ?? value.startLocation
                let dx = value.location.x - previous.x
                let dy = value.location.y - previous.y
                last = value.location
                drag(lookUnits(dx, curve), lookUnits(dy, curve), lean(dx, dy))
            }
            .onEnded { _ in
                last = nil
                peek = 0
                drag(0, 0, 0)
            }
    }

    private func lean(_ dx: CGFloat, _ dy: CGFloat) -> Int32 {
        guard stationary, abs(dx) >= abs(dy) else {
            peek = 0
            return 0
        }
        peek += dx
        if abs(peek) > 48 {
            peek = 0
            return 0
        }
        return clampInt(Int32(peek * 28), -1000, 1000)
    }
}

struct UtilityBar: View {
    var crouch: Bool
    var ads: Bool
    var perform: (String, Bool) -> Void

    var body: some View {
        HStack(spacing: 8) {
            chip("control.crouch", on: crouch) { perform("crouch", false) }
            chip("control.ads", on: ads) { perform("ads", false) }
            chip("control.reload", on: false) { perform("reload", false) }
            holdChip("control.use") { perform("use", $0) }
            chip("control.slot", on: false) { perform("slot", false) }
        }
    }

    private func chip(_ key: String, on: Bool, action: @escaping () -> Void) -> some View {
        Button(phrase(key), action: action)
            .buttonStyle(UtilityStyle(on: on))
            .accessibilityIdentifier(key)
    }

    private func holdChip(_ key: String, down: @escaping (Bool) -> Void) -> some View {
        Text(phrase(key))
            .font(.caption.bold())
            .frame(minWidth: 64, minHeight: 36)
            .background(Palette.bone.opacity(0.16))
            .foregroundStyle(Palette.bone)
            .clipShape(RoundedRectangle(cornerRadius: 6))
            .gesture(DragGesture(minimumDistance: 0).onChanged { _ in down(true) }.onEnded { _ in down(false) })
            .accessibilityIdentifier(key)
    }
}

struct UtilityStyle: ButtonStyle {
    var on: Bool

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.caption.bold())
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            .frame(minWidth: 64, minHeight: 36)
            .background(on ? Palette.hazard : Palette.bone.opacity(configuration.isPressed ? 0.28 : 0.16))
            .foregroundStyle(on ? Palette.ink : Palette.bone)
            .clipShape(RoundedRectangle(cornerRadius: 6))
    }
}

private func clampStick(_ value: CGFloat) -> Int32 {
    Int32(max(-1000, min(1000, value * 18)))
}

/// [ASSUMPTION] Drag gains: linear ×6, mild ×8, strong ×8 plus a square term.
func lookUnits(_ delta: CGFloat, _ curve: String) -> Int32 {
    let magnitude = abs(delta)
    let sign: CGFloat = delta < 0 ? -1 : 1
    let shaped: CGFloat
    switch curve {
    case "linear":
        shaped = magnitude * 6
    case "strong":
        shaped = magnitude * 8 + magnitude * magnitude / 12.0
    default:
        shaped = magnitude * 8
    }
    return Int32(sign * min(shaped, 4000))
}
