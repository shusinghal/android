import Foundation

public struct StoredCurationMetadata: Codable, Sendable {
    public let score: Double
    public let rejectionReason: PhotoRejectionReason
    public let clusterID: String
    public let isBestTake: Bool
    public let analyzedAt: Date
}

/// Keeps Footage's analysis metadata separate from the user's original photo files.
/// PhotoKit does not provide a safe general-purpose EXIF write path for originals.
public actor CurationMetadataStore {
    private let fileURL: URL
    private let encoder = JSONEncoder()
    private let decoder = JSONDecoder()

    public init(fileURL: URL) {
        self.fileURL = fileURL
        encoder.dateEncodingStrategy = .iso8601
        decoder.dateDecodingStrategy = .iso8601
    }

    public static func applicationStore() throws -> CurationMetadataStore {
        let directory = try FileManager.default.url(
            for: .applicationSupportDirectory,
            in: .userDomainMask,
            appropriateFor: nil,
            create: true
        ).appendingPathComponent("Footage", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        return CurationMetadataStore(fileURL: directory.appendingPathComponent("curation-metadata.json"))
    }

    public func load() throws -> [String: StoredCurationMetadata] {
        guard FileManager.default.fileExists(atPath: fileURL.path) else { return [:] }
        do {
            return try decoder.decode([String: StoredCurationMetadata].self, from: Data(contentsOf: fileURL))
        } catch {
            throw PersistenceError.corruptMetadata
        }
    }

    public func save(_ result: CurationResult) throws {
        let bestTakeIDs = Set(result.keepers.map(\.id))
        let timestamp = Date()
        var records: [String: StoredCurationMetadata] = [:]
        for cluster in result.clusters {
            for photo in cluster.photos {
                records[photo.id] = StoredCurationMetadata(
                    score: photo.qualityScore,
                    rejectionReason: photo.rejectionReason,
                    clusterID: cluster.id,
                    isBestTake: bestTakeIDs.contains(photo.id),
                    analyzedAt: timestamp
                )
            }
        }
        let data = try encoder.encode(records)
        try data.write(to: fileURL, options: .atomic)
    }

    public enum PersistenceError: Error {
        case corruptMetadata
    }
}
