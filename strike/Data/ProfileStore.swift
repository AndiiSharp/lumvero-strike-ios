import Foundation
import SwiftData
import Observation
import LumveroCore

@Model
final class SaveEnvelope {
    var version: Int
    var payload: Data

    init(version: Int, payload: Data) {
        self.version = version
        self.payload = payload
    }
}

@MainActor
@Observable
final class ProfileStore {
    var profile: ProfileSnapshot
    let container: ModelContainer

    init() {
        let schema = Schema([SaveEnvelope.self])
        let stored = ModelConfiguration(schema: schema, isStoredInMemoryOnly: false)
        let memory = ModelConfiguration(schema: schema, isStoredInMemoryOnly: true)
        let box: ModelContainer
        if let disk = try? ModelContainer(for: schema, configurations: [stored]) {
            box = disk
        } else if let ram = try? ModelContainer(for: schema, configurations: [memory]) {
            box = ram
        } else {
            fatalError("SwiftData container could not be created")
        }
        container = box
        let context = box.mainContext
        if let row = try? context.fetch(FetchDescriptor<SaveEnvelope>()).first,
           let migrated = try? SaveMigration.migrate(row.payload, injectedSeed: 1) {
            profile = migrated
        } else {
            var seed = UInt64.random(in: 1...UInt64.max)
            if seed == 0 { seed = 1 }
            profile = ProfileSnapshot.fresh(seed: seed)
            persist(context)
        }
    }

    func update(_ body: (inout ProfileSnapshot) -> Void) {
        body(&profile)
        persist(container.mainContext)
    }

    private func persist(_ context: ModelContext) {
        guard let data = try? JSONEncoder().encode(profile) else { return }
        if let row = try? context.fetch(FetchDescriptor<SaveEnvelope>()).first {
            row.version = profile.schemaVersion
            row.payload = data
        } else {
            context.insert(SaveEnvelope(version: profile.schemaVersion, payload: data))
        }
        try? context.save()
    }
}
