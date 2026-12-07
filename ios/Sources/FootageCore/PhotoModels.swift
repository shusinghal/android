import Foundation

public struct PhotoCandidate: Identifiable, Hashable, Sendable {
    public let id: String
    public let creationDate: Date?
    public let qualityScore: Double

    public init(id: String, creationDate: Date? = nil, qualityScore: Double) {
        self.id = id
        self.creationDate = creationDate
        self.qualityScore = min(100, max(0, qualityScore.isFinite ? qualityScore : 0))
    }
}

public struct PhotoCluster: Identifiable, Hashable, Sendable {
    public let id: String
    public let photos: [PhotoCandidate]
    public var bestTake: PhotoCandidate? { photos.first }

    public init(photos: [PhotoCandidate]) {
        self.photos = photos.sorted {
            if $0.qualityScore != $1.qualityScore { return $0.qualityScore > $1.qualityScore }
            return $0.id < $1.id
        }
        self.id = self.photos.first?.id ?? UUID().uuidString
    }
}

public struct CurationResult: Sendable {
    public let clusters: [PhotoCluster]
    public let keepers: [PhotoCandidate]
    public let review: [PhotoCluster]

    public init(clusters: [PhotoCluster], keeperThreshold: Double) {
        self.clusters = clusters
        self.keepers = clusters.compactMap { cluster in
            guard let best = cluster.bestTake, best.qualityScore > keeperThreshold else { return nil }
            return best
        }.sorted {
            if $0.qualityScore != $1.qualityScore { return $0.qualityScore > $1.qualityScore }
            return $0.id < $1.id
        }
        self.review = clusters.filter { cluster in
            guard let best = cluster.bestTake else { return false }
            return best.qualityScore <= keeperThreshold || cluster.photos.count > 1
        }
    }
}

public struct CurationConfiguration: Sendable {
    public let similarityThreshold: Double
    public let keeperThreshold: Double

    public init(similarityThreshold: Double = 0.88, keeperThreshold: Double = 70) {
        self.similarityThreshold = min(1, max(-1, similarityThreshold))
        self.keeperThreshold = min(100, max(0, keeperThreshold))
    }
}
