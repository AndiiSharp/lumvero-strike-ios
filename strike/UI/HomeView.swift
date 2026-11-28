import SwiftUI
import LumveroCore

struct HomeView: View {
    var open: (AppScreen) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 18) {
            HStack(spacing: 10) {
                ChevronMark()
                Text(phrase("home.title")).font(.title.bold()).foregroundStyle(Palette.bone)
            }
            Text(phrase("home.tagline")).foregroundStyle(Palette.bone.opacity(0.75))
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                modeButton("home.gefecht", .match(.gefecht, .kernhof))
                modeButton("home.objekt", .match(.objekt, .langhof))
                modeButton("home.freikampf", .match(.deathmatch, .ringgasse))
                modeButton("home.schwarm", .match(.schwarm, .turmwerk))
                modeButton("home.scharf", .match(.scharf, .firstgrat))
                modeButton("home.tutorial", .tutorial)
            }
            HStack {
                link("home.loadout", .loadout)
                link("home.profile", .profile)
                link("home.settings", .settings)
                link("home.about", .about)
            }
            Spacer()
        }
        .padding(24)
    }

    private func modeButton(_ key: String, _ screen: AppScreen) -> some View {
        Button(phrase(key)) { open(screen) }
            .buttonStyle(BoneButton())
    }

    private func link(_ key: String, _ screen: AppScreen) -> some View {
        Button(phrase(key)) { open(screen) }
            .font(.subheadline.bold())
            .foregroundStyle(Palette.hazard)
    }
}

struct BoneButton: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline)
            .frame(maxWidth: .infinity, minHeight: 64)
            .background(Palette.bone.opacity(configuration.isPressed ? 0.7 : 1))
            .foregroundStyle(Palette.ink)
            .clipShape(RoundedRectangle(cornerRadius: 8))
    }
}

struct ChevronMark: View {
    var body: some View {
        Canvas { context, size in
            for index in 0..<3 {
                var path = Path()
                let shift = CGFloat(index) * 10
                path.move(to: CGPoint(x: 4 + shift, y: size.height * 0.2))
                path.addLine(to: CGPoint(x: 18 + shift, y: size.height * 0.5))
                path.addLine(to: CGPoint(x: 4 + shift, y: size.height * 0.8))
                context.stroke(path, with: .color(index == 2 ? Palette.hazard : Palette.bone), lineWidth: 3)
            }
        }
        .frame(width: 48, height: 36)
        .accessibilityLabel(phrase("home.mark"))
    }
}
