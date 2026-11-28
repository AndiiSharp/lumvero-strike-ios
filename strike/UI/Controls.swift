import SwiftUI

/// Spec 5. Left stick, right drag, fire only inside the reticle cone.
struct StickPad: View {
    var changed: (Int32, Int32) -> Void
    @State private var origin: CGPoint = .zero

    var body: some View {
        Circle()
            .stroke(Palette.bone.opacity(0.8), lineWidth: 2)
            .frame(width: 120, height: 120)
            .contentShape(Circle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { value in
                        if origin == .zero { origin = value.startLocation }
                        let dx = value.location.x - value.startLocation.x
                        let dy = value.startLocation.y - value.location.y
                        changed(clampStick(dx), clampStick(dy))
                    }
                    .onEnded { _ in
                        origin = .zero
                        changed(0, 0)
                    }
            )
            .accessibilityLabel(phrase("control.stick"))
    }
}

struct LookPad: View {
    var showFire: Bool
    var drag: (Int32, Int32, Int32) -> Void
    var fire: () -> Void
    @State private var last: CGPoint?

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            RoundedRectangle(cornerRadius: 12)
                .fill(Palette.bone.opacity(0.08))
                .frame(width: 180, height: 140)
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            let previous = last ?? value.startLocation
                            let dx = value.location.x - previous.x
                            let dy = value.location.y - previous.y
                            last = value.location
                            let lean: Int32 = abs(dx) > abs(dy) && abs(dx) < 24 ? Int32(dx * 40) : 0
                            drag(Int32(dx * 8), Int32(dy * 8), lean)
                        }
                        .onEnded { _ in last = nil }
                )
            if showFire {
                Button(phrase("control.fire"), action: fire)
                    .buttonStyle(BoneButton())
                    .frame(width: 84, height: 52)
                    .padding(8)
            }
        }
        .accessibilityLabel(phrase("control.look"))
    }
}

private func clampStick(_ value: CGFloat) -> Int32 {
    Int32(max(-1000, min(1000, value * 18)))
}
