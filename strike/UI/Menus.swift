import SwiftUI
import LumveroCore

struct LoadoutView: View {
    @Environment(ProfileStore.self) private var store
    @State private var slot = 0
    var back: () -> Void

    var body: some View {
        menu(phrase("home.loadout")) {
            slots
            weapons
            Text(phrase("loadout.note")).foregroundStyle(Palette.bone.opacity(0.7))
        }
    }

    private var slots: some View {
        HStack(spacing: 12) {
            ForEach(0..<3, id: \.self) { index in
                Button("\(index + 1)  \(name(index))") { slot = index }
                    .foregroundStyle(slot == index ? Palette.hazard : Palette.bone)
                    .accessibilityIdentifier("preset.\(index)")
            }
        }
    }

    private var weapons: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(UnlockTable.primaries(xp: store.profile.xp), id: \.self) { weapon in
                Button(phrase(weapon.displayKey)) { equip(weapon) }
                    .foregroundStyle(armed(weapon) ? Palette.hazard : Palette.bone)
                    .accessibilityIdentifier("weapon.\(weapon.rawValue)")
            }
        }
    }

    private func name(_ index: Int) -> String {
        let raw = store.profile.presets[index].primary
        return phrase(WeaponId(rawValue: raw)?.displayKey ?? "weapon.leiste")
    }

    private func armed(_ weapon: WeaponId) -> Bool {
        store.profile.presets[slot].primary == weapon.rawValue
    }

    private func equip(_ weapon: WeaponId) {
        store.update { $0.presets[slot].primary = weapon.rawValue }
    }
}

struct ProfileView: View {
    @Environment(ProfileStore.self) private var store
    var back: () -> Void

    var body: some View {
        menu(phrase("home.profile")) {
            Text(phrase(RankTable.key(xp: store.profile.xp))).font(.title2).foregroundStyle(Palette.hazard)
            Text("XP \(store.profile.xp)").foregroundStyle(Palette.bone)
            Text("\(phrase("profile.kills")) \(store.profile.kills)").foregroundStyle(Palette.bone)
            Text("\(phrase("profile.deaths")) \(store.profile.deaths)").foregroundStyle(Palette.bone)
            Text("\(phrase("profile.wins")) \(store.profile.wins)").foregroundStyle(Palette.bone)
        }
    }
}

struct SettingsView: View {
    @Environment(ProfileStore.self) private var store
    var back: () -> Void

    var body: some View {
        menu(phrase("home.settings")) { form }
    }

    private var form: some View {
        VStack(alignment: .leading, spacing: 10) {
            Toggle(phrase("settings.haptics"), isOn: binding(\.haptics))
            Toggle(phrase("settings.subtitles"), isOn: binding(\.subtitles))
            Toggle(phrase("settings.motion"), isOn: binding(\.reducedMotion))
            Toggle(phrase("settings.mirror"), isOn: binding(\.leftHand))
            Toggle(phrase("settings.gyro"), isOn: binding(\.gyro))
            Stepper(phrase("settings.fov"), value: fovBinding, in: Tuning.fovMin...Tuning.fovMax)
            Stepper(phrase("settings.assist"), value: assistBinding, in: 0...3)
            Button(curveLabel, action: cycleCurve).foregroundStyle(Palette.hazard)
            Button(paletteLabel, action: cyclePalette).foregroundStyle(Palette.hazard)
        }
        .tint(Palette.hazard)
        .foregroundStyle(Palette.bone)
    }

    private var curveLabel: String {
        "\(phrase("settings.curve")) \(phrase("curve.\(store.profile.settings.curve)"))"
    }

    private var paletteLabel: String {
        "\(phrase("settings.palette")) \(phrase("palette.\(store.profile.settings.palette)"))"
    }

    private func cycleCurve() {
        let order = ["linear", "mild", "strong"]
        store.update { profile in
            let index = order.firstIndex(of: profile.settings.curve) ?? 0
            profile.settings.curve = order[(index + 1) % order.count]
        }
    }

    private func cyclePalette() {
        let order = PaletteId.allCases.map(\.rawValue)
        store.update { profile in
            let index = order.firstIndex(of: profile.settings.palette) ?? 0
            profile.settings.palette = order[(index + 1) % order.count]
        }
    }

    private func binding(_ key: WritableKeyPath<SettingsSnapshot, Bool>) -> Binding<Bool> {
        Binding(
            get: { store.profile.settings[keyPath: key] },
            set: { value in store.update { $0.settings[keyPath: key] = value } }
        )
    }

    private var fovBinding: Binding<Int> {
        Binding(
            get: { store.profile.settings.fov },
            set: { value in store.update { $0.settings.fov = value } }
        )
    }

    private var assistBinding: Binding<Int> {
        Binding(
            get: { store.profile.settings.aimAssist },
            set: { value in store.update { $0.settings.aimAssist = value } }
        )
    }
}

struct AboutView: View {
    var back: () -> Void

    var body: some View {
        menu(phrase("home.about")) {
            Text(phrase("about.body")).foregroundStyle(Palette.bone)
            Text(phrase("about.offline")).foregroundStyle(Palette.bone.opacity(0.75))
        }
    }
}

private struct Menu<Content: View>: View {
    var title: String
    var back: () -> Void
    @ViewBuilder var content: () -> Content

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Button(phrase("common.back"), action: back)
                    .foregroundStyle(Palette.hazard)
                    .accessibilityIdentifier("common.back")
                Text(title).font(.largeTitle.bold()).foregroundStyle(Palette.bone)
                content()
            }
            .padding(24)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

extension LoadoutView {
    private func menu<Content: View>(_ title: String, @ViewBuilder content: @escaping () -> Content) -> some View {
        Menu(title: title, back: back, content: content)
    }
}

extension ProfileView {
    private func menu<Content: View>(_ title: String, @ViewBuilder content: @escaping () -> Content) -> some View {
        Menu(title: title, back: back, content: content)
    }
}

extension SettingsView {
    private func menu<Content: View>(_ title: String, @ViewBuilder content: @escaping () -> Content) -> some View {
        Menu(title: title, back: back, content: content)
    }
}

extension AboutView {
    private func menu<Content: View>(_ title: String, @ViewBuilder content: @escaping () -> Content) -> some View {
        Menu(title: title, back: back, content: content)
    }
}
