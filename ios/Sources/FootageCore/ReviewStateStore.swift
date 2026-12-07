import Foundation

/// Persists reversible, app-local review decisions. It never deletes Photos assets.
public actor ReviewStateStore {
    private let fileURL: URL
    private let encoder = JSONEncoder()
    private let decoder = JSONDecoder()

    public init(fileURL: URL) {
        self.fileURL = fileURL
    }

    public static func applicationStore() throws -> ReviewStateStore {
        let directory = try FileManager.default.url(
            for: .applicationSupportDirectory,
            in: .userDomainMask,
            appropriateFor: nil,
            create: true
        ).appendingPathComponent("Footage", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        return ReviewStateStore(fileURL: directory.appendingPathComponent("review-state.json"))
    }

    public func load() throws -> ReviewState {
        guard FileManager.default.fileExists(atPath: fileURL.path) else { return ReviewState() }
        do {
            return try decoder.decode(ReviewState.self, from: Data(contentsOf: fileURL))
        } catch {
            throw PersistenceError.corruptState
        }
    }

    public func save(_ state: ReviewState) throws {
        let directory = fileURL.deletingLastPathComponent()
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        let data = try encoder.encode(state)
        try data.write(to: fileURL, options: .atomic)
    }

    public enum PersistenceError: Error {
        case corruptState
    }
}
