import Foundation

public enum CurationError: Error, Equatable {
    case duplicatePhotoIdentifier(String)
    case invalidSimilarity(String, String)
}

public struct CurationEngine: Sendable {
    public let configuration: CurationConfiguration

    public init(configuration: CurationConfiguration = .init()) {
        self.configuration = configuration
    }

    /// Similarity is evaluated before quality ranking. Connected components prevent
    /// input-order-dependent grouping when A≈B and B≈C, even if A is not directly ≈C.
    public func curate(
        _ photos: [PhotoCandidate],
        similarity: @Sendable (_ firstID: String, _ secondID: String) async throws -> Double
    ) async throws -> CurationResult {
        var seen = Set<String>()
        for photo in photos where !seen.insert(photo.id).inserted {
            throw CurationError.duplicatePhotoIdentifier(photo.id)
        }
        guard !photos.isEmpty else { return CurationResult(clusters: [], keeperThreshold: configuration.keeperThreshold) }

        var parent = Array(photos.indices)
        func root(_ index: Int, _ parent: inout [Int]) -> Int {
            var current = index
            while parent[current] != current {
                parent[current] = parent[parent[current]]
                current = parent[current]
            }
            return current
        }

        if photos.count > 1 {
            for i in 0..<(photos.count - 1) {
                for j in (i + 1)..<photos.count {
                    let score = try await similarity(photos[i].id, photos[j].id)
                    guard score.isFinite, (-1...1).contains(score) else {
                        throw CurationError.invalidSimilarity(photos[i].id, photos[j].id)
                    }
                    if score >= configuration.similarityThreshold {
                        let a = root(i, &parent)
                        let b = root(j, &parent)
                        if a != b { parent[b] = a }
                    }
                }
            }
        }

        var groups: [Int: [PhotoCandidate]] = [:]
        for index in photos.indices {
            groups[root(index, &parent), default: []].append(photos[index])
        }
        let clusters = groups.values.map(PhotoCluster.init(photos:)).sorted {
            let a = $0.bestTake?.creationDate ?? .distantPast
            let b = $1.bestTake?.creationDate ?? .distantPast
            if a != b { return a > b }
            return ($0.bestTake?.id ?? "") < ($1.bestTake?.id ?? "")
        }
        return CurationResult(clusters: clusters, keeperThreshold: configuration.keeperThreshold)
    }
}
