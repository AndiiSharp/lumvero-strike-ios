import SwiftUI

struct RootView: View {
    @Environment(\.scenePhase) private var scenePhase
    @State private var screen: AppScreen = LaunchRoute.screen()

    var body: some View {
        ZStack {
            Palette.ink.ignoresSafeArea()
            switch screen {
            case .home:
                HomeView(open: { screen = $0 })
            case .match(let mode, let map, let demo):
                MatchScreen(mode: mode, map: map, demo: demo, back: { screen = .home })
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
            NotificationCenter.default.post(name: .lumveroSim, object: phase != .active)
        }
    }
}

extension Notification.Name {
    /// [ASSUMPTION] The sim pauses whenever the scene is not active, and resumes when it is.
    static let lumveroSim = Notification.Name("lumvero.sim")
}
