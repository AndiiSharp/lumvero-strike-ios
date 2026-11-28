import SwiftUI
import LumveroCore

struct LoadoutView: View {
    @Environment(ProfileStore.self) private var store
    var back: () -> Void
    var body: some View {
        menu(phrase("home.loadout")) {
            ForEach(0..<3, id: \.self) { index in
                let preset = store.profile.presets[index]
                Text("\(index + 1)  \(preset.primary)")
                    .foregroundStyle(Palette.bone)
            }
            Text(phrase("loadout.note")).foregroundStyle(Palette.bone.opacity(0.7))
        }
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
        }
    }
}

struct SettingsView: View {
    @Environment(ProfileStore.self) private var store
    var back: () -> Void
    var body: some View {
        menu(phrase("home.settings")) {
            Toggle(phrase("settings.haptics"), isOn: binding(\.haptics))
            Toggle(phrase("settings.subtitles"), isOn: binding(\.subtitles))
            Toggle(phrase("settings.motion"), isOn: binding(\.reducedMotion))
            Toggle(phrase("settings.mirror"), isOn: binding(\.leftHand))
            Toggle(phrase("settings.gyro"), isOn: binding(\.gyro))
            Stepper(phrase("settings.fov"), value: fovBinding, in: Tuning.fovMin...Tuning.fovMax)
                .foregroundStyle(Palette.bone)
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
        VStack(alignment: .leading, spacing: 16) {
            Button(phrase("common.back"), action: back).foregroundStyle(Palette.hazard)
            Text(title).font(.largeTitle.bold()).foregroundStyle(Palette.bone)
            content()
            Spacer()
        }
        .padding(24)
    }
}

extension LoadoutView {
    private func menu<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        Menu(title: title, back: back, content: content)
    }
}

extension ProfileView {
    private func menu<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        Menu(title: title, back: back, content: content)
    }
}

extension SettingsView {
    private func menu<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        Menu(title: title, back: back, content: content)
    }
}

extension AboutView {
    private func menu<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        Menu(title: title, back: back, content: content)
    }
}
