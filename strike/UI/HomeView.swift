import SwiftUI
import LumveroCore

struct HomeView: View {
    var open: (AppScreen) -> Void
    @State private var map: MapId = .kernhof

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                header
                Text(phrase("home.tagline")).foregroundStyle(Palette.bone.opacity(0.75))
                Text(phrase("home.map")).font(.subheadline.bold()).foregroundStyle(Palette.hazard)
                mapChips
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                    modeButton("home.gefecht", .match(.gefecht, map, false))
                    modeButton("home.objekt", .match(.objekt, map, false))
                    modeButton("home.freikampf", .match(.deathmatch, map, false))
                    modeButton("home.schwarm", .match(.schwarm, map, false))
                    modeButton("home.scharf", .match(.scharf, .firstgrat, false))
                    modeButton("home.tutorial", .tutorial)
                }
                HStack(spacing: 16) {
                    link("home.loadout", .loadout)
                    link("home.profile", .profile)
                    link("home.settings", .settings)
                    link("home.about", .about)
                }
            }
            .padding(20)
        }
    }

    private var header: some View {
        HStack(spacing: 10) {
            ChevronMark()
            Text(phrase("home.title")).font(.title.bold()).foregroundStyle(Palette.bone)
        }
    }

    private var mapChips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(MapId.allCases, id: \.self) { id in
                    Button(phrase("map.\(id.rawValue)")) { map = id }
                        .font(.subheadline.bold())
                        .padding(.horizontal, 10)
                        .padding(.vertical, 8)
                        .background(map == id ? Palette.hazard : Palette.bone.opacity(0.18))
                        .foregroundStyle(map == id ? Palette.ink : Palette.bone)
                        .clipShape(RoundedRectangle(cornerRadius: 6))
                        .accessibilityIdentifier("map.\(id.rawValue)")
                }
            }
        }
    }

    private func modeButton(_ key: String, _ screen: AppScreen) -> some View {
        Button(phrase(key)) { open(screen) }
            .buttonStyle(BoneButton())
            .accessibilityIdentifier(key)
    }

    private func link(_ key: String, _ screen: AppScreen) -> some View {
        Button(phrase(key)) { open(screen) }
            .font(.subheadline.bold())
            .foregroundStyle(Palette.hazard)
            .accessibilityIdentifier(key)
    }
}

struct BoneButton: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.bold())
            .multilineTextAlignment(.center)
            .minimumScaleFactor(0.7)
            .lineLimit(2)
            .frame(maxWidth: .infinity, minHeight: 52)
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
                let color = index == 2 ? Palette.hazard : Palette.bone
                context.stroke(path, with: .color(color), lineWidth: 3)
            }
        }
        .frame(width: 48, height: 36)
        .accessibilityLabel(phrase("home.mark"))
    }
}
