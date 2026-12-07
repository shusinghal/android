import Foundation

/// The scoring model is injected. Do not substitute an unvalidated heuristic for
/// the Android app's learned quality model or claim model parity without validation.
public protocol PhotoQualityScoring: Sendable {
    func score(photoID: String) async throws -> Double
}

public enum QualityScoringError: Error, Equatable {
    case modelUnavailable
    case inferenceFailed(String)
}

public struct UnavailableQualityScorer: PhotoQualityScoring {
    public init() {}
    public func score(photoID: String) async throws -> Double {
        throw QualityScoringError.modelUnavailable
    }
}
