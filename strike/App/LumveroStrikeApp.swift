import SwiftUI
import SwiftData
import UIKit

/// Spec 7. SwiftUI shell. The simulation pauses when the scene is in the background.
@main
struct LumveroStrikeApp: App {
    @State private var store = ProfileStore()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(store)
                .preferredColorScheme(.dark)
                .onAppear { OrientationLock.landscape() }
        }
        .modelContainer(store.container)
    }
}
