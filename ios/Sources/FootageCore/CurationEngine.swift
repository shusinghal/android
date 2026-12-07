import Foundation

public enum CurationError: Error, Equatable {
    case duplicatePhotoIdentifier(String)
    case invalidSimilarity(String, String)
    case missingFeatures(String)
}

public struct CurationEngine: Sendable {
    public let configuration: CurationConfiguration

    public init(configuration: CurationConfiguration = .init()) {
        self.configuration = configuration
    }

    public func curate(
        _ photos: [PhotoCandidate],
        features: [String: PhotoFeatures],
        deepAnalysis: Bool
    ) async throws -> CurationResult {
        for photo in photos where features[photo.id] == nil {
            throw CurationError.missingFeatures(photo.id)
        }
        return try await curate(photos) { firstID, secondID in
            guard let first = features[firstID], let second = features[secondID] else {
                throw CurationError.missingFeatures(firstID)
            }
            return DisentangledAffinity.score(first, second, deepAnalysis: deepAnalysis)
        }
    }

    /// Mirrors Android's complete-link guard: a cluster merge is accepted only
    /// when every cross-cluster photo pair meets the affinity threshold.
    public func curate(
        _ photos: [PhotoCandidate],
        similarity: @Sendable (_ firstID: String, _ secondID: String) async throws -> Double
    ) async throws -> CurationResult {
        var seen = Set<String>()
        for photo in photos where !seen.insert(photo.id).inserted {
            throw CurationError.duplicatePhotoIdentifier(photo.id)
        }
        guard !photos.isEmpty else { return CurationResult(clusters: [], keeperThreshold: configuration.keeperThreshold) }
        let orderedPhotos = photos.sorted {
            let firstDate = $0.creationDate ?? .distantPast
            let secondDate = $1.creationDate ?? .distantPast
            if firstDate != secondDate { return firstDate < secondDate }
            return $0.id < $1.id
        }

        let count = orderedPhotos.count
        var affinity = Array(repeating: Array(repeating: 0.0, count: count), count: count)
        if count > 1 {
            for i in 0..<(count - 1) {
                for j in (i + 1)..<count {
                    let value = try await similarity(orderedPhotos[i].id, orderedPhotos[j].id)
                    guard value.isFinite, (0...1).contains(value) else {
                        throw CurationError.invalidSimilarity(orderedPhotos[i].id, orderedPhotos[j].id)
                    }
                    affinity[i][j] = value
                    affinity[j][i] = value
                }
            }
        }

        var parent = Array(0..<count)
        var members = Dictionary(uniqueKeysWithValues: (0..<count).map { ($0, Set([$0])) })

        func root(_ index: Int, _ parents: inout [Int]) -> Int {
            var current = index
            while parents[current] != current {
                parents[current] = parents[parents[current]]
                current = parents[current]
            }
            return current
        }

        if count > 1 {
            for i in 0..<(count - 1) {
                for j in (i + 1)..<count {
                    guard affinity[i][j] >= configuration.similarityThreshold else { continue }
                    let leftRoot = root(i, &parent)
                    let rightRoot = root(j, &parent)
                    if leftRoot == rightRoot { continue }
                    let left = members[leftRoot] ?? []
                    let right = members[rightRoot] ?? []
                    let compatible = left.allSatisfy { a in
                        right.allSatisfy { b in affinity[a][b] >= configuration.similarityThreshold }
                    }
                    guard compatible else { continue }
                    parent[rightRoot] = leftRoot
                    members[leftRoot] = left.union(right)
                    members.removeValue(forKey: rightRoot)
                }
            }
        }

        var groups: [Int: [PhotoCandidate]] = [:]
        for index in photos.indices {
            groups[root(index, &parent), default: []].append(orderedPhotos[index])
        }
        let clusters = groups.values.map(PhotoCluster.init(photos:)).sorted {
            let a = $0.photos.first?.creationDate ?? .distantPast
            let b = $1.photos.first?.creationDate ?? .distantPast
            if a != b { return a > b }
            return ($0.photos.first?.id ?? "") < ($1.photos.first?.id ?? "")
        }
        return CurationResult(clusters: clusters, keeperThreshold: configuration.keeperThreshold)
    }
}
