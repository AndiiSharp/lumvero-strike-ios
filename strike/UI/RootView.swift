import SwiftUI
import LumveroCore

struct RootView: View {
    @Environment(ProfileStore.self) private var store
    @Environment(\.scenePhase) private var scenePhase
    @State private var screen: AppScreen = .home

    var body: some View {
        ZStack {
            Palette.ink.ignoresSafeArea()
            switch screen {
            case .home:
                HomeView(open: { screen = $0 })
            case .match(let mode, let map):
                MatchScreen(mode: mode, map: map, back: { screen = .home })
            case .loadout:
                LoadoutView(back: { screen = .home })
            case .profile:
                ProfileView(back: { screen = .home })
            case .settings:
                SettingsView(back: { screen = .home })
            case .about:
                AboutView(back: { screen = .home })
            case .tutorial:
                MatchScreen(mode: .scharf, map: .firstgrat, tutorial: true, back: { screen = .home })
            }
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .background {
                NotificationCenter.default.post(name: .lumveroPause, object: nil)
            }
        }
    }
}

extension Notification.Name {
    static let lumveroPause = Notification.Name("lumvero.pause")
}
