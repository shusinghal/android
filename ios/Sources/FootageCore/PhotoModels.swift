import Foundation

public enum PhotoRejectionReason: String, Codable, Sendable {
    case none, blurry, eyesClosed, badExpression, poorLighting, poorComposition
    case duplicate, lowQuality, manual, utility, noSubject, analysisFailed
}

public struct PhotoCandidate: Identifiable, Hashable, Sendable {
    public let id: String
    public let creationDate: Date?
    public let qualityScore: Double
    public let rejectionReason: PhotoRejectionReason

    public init(
        id: String,
        creationDate: Date? = nil,
        qualityScore: Double,
        rejectionReason: PhotoRejectionReason = .none
    ) {
        self.id = id
        self.creationDate = creationDate
        self.qualityScore = min(100, max(0, qualityScore.isFinite ? qualityScore : 0))
        self.rejectionReason = rejectionReason
    }

    public var isKeeperEligible: Bool { rejectionReason == .none }
}

public struct PhotoCluster: Identifiable, Hashable, Sendable {
    public let id: String
    public let photos: [PhotoCandidate]
    public var bestTake: PhotoCandidate? {
        photos.first(where: \.isKeeperEligible) ?? photos.first
    }

    public init(photos: [PhotoCandidate]) {
        self.photos = photos.sorted {
            if $0.qualityScore != $1.qualityScore { return $0.qualityScore > $1.qualityScore }
            return $0.id < $1.id
        }
        self.id = self.photos.first?.id ?? UUID().uuidString
    }

    public var keeperCandidate: PhotoCandidate? {
        photos.filter(\.isKeeperEligible).first
    }
}

public struct CurationResult: Sendable {
    public let clusters: [PhotoCluster]
    public let keepers: [PhotoCandidate]
    public let review: [PhotoCluster]

    public init(clusters: [PhotoCluster], keeperThreshold: Double) {
        self.clusters = clusters
        self.keepers = clusters.compactMap { cluster in
            guard let best = cluster.keeperCandidate, best.qualityScore > keeperThreshold else { return nil }
            return best
        }.sorted {
            if $0.qualityScore != $1.qualityScore { return $0.qualityScore > $1.qualityScore }
            return $0.id < $1.id
        }
        self.review = clusters.filter { cluster in
            (cluster.keeperCandidate.map { $0.qualityScore <= keeperThreshold } ?? true)
                || cluster.photos.count > 1
        }
    }
}

public struct CurationConfiguration: Sendable {
    /// Composite visual-affinity score used by the Android complete-link clustering pass.
    public let similarityThreshold: Double
    /// Best Take requires a score strictly greater than this value.
    public let keeperThreshold: Double

    public init(similarityThreshold: Double = 0.48, keeperThreshold: Double = 70) {
        self.similarityThreshold = min(1, max(0, similarityThreshold))
        self.keeperThreshold = min(100, max(0, keeperThreshold))
    }
}
