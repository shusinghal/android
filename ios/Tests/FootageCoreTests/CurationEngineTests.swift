import XCTest
@testable import FootageCore

final class CurationEngineTests: XCTestCase {
    private func photo(_ id: String, _ score: Double) -> PhotoCandidate {
        PhotoCandidate(id: id, qualityScore: score)
    }

    func testEmptyInputReturnsEmptyResult() async throws {
        let result = try await CurationEngine().curate([]) { _, _ in 0 }
        XCTAssertTrue(result.clusters.isEmpty)
        XCTAssertTrue(result.keepers.isEmpty)
        XCTAssertTrue(result.review.isEmpty)
    }

    func testSinglePhotoAboveThresholdIsKeeper() async throws {
        let result = try await CurationEngine().curate([photo("a", 71)]) { _, _ in 0 }
        XCTAssertEqual(result.keepers.map(\.id), ["a"])
        XCTAssertTrue(result.review.isEmpty)
    }

    func testScoreExactly70DoesNotPassExclusiveThreshold() async throws {
        let result = try await CurationEngine().curate([photo("a", 70)]) { _, _ in 0 }
        XCTAssertTrue(result.keepers.isEmpty)
        XCTAssertEqual(result.review.count, 1)
    }

    func testBelowThresholdIsReview() async throws {
        let result = try await CurationEngine().curate([photo("a", 0)]) { _, _ in 0 }
        XCTAssertTrue(result.keepers.isEmpty)
        XCTAssertEqual(result.review.first?.bestTake?.id, "a")
    }

    func testSimilarPhotosProduceOneBestTakeSortedByScore() async throws {
        let input = [photo("low", 73), photo("high", 96), photo("mid", 81)]
        let result = try await CurationEngine().curate(input) { _, _ in 0.95 }
        XCTAssertEqual(result.clusters.count, 1)
        XCTAssertEqual(result.clusters[0].photos.map(\.id), ["high", "mid", "low"])
        XCTAssertEqual(result.keepers.map(\.id), ["high"])
    }

    func testDifferentPhotosRemainSeparateClusters() async throws {
        let result = try await CurationEngine().curate([photo("a", 90), photo("b", 80)]) { _, _ in 0.2 }
        XCTAssertEqual(result.clusters.count, 2)
        XCTAssertEqual(Set(result.keepers.map(\.id)), ["a", "b"])
    }

    func testSimilarityThresholdIsInclusive() async throws {
        let result = try await CurationEngine(configuration: .init(similarityThreshold: 0.48))
            .curate([photo("a", 90), photo("b", 95)]) { _, _ in 0.48 }
        XCTAssertEqual(result.clusters.count, 1)
        XCTAssertEqual(result.keepers.map(\.id), ["b"])
    }

    func testCompleteLinkRejectsWeakSimilarityChainsIndependentOfInputOrdering() async throws {
        let sim: @Sendable (String, String) -> Double = { a, b in
            Set([a, b]) == Set(["a", "b"]) || Set([a, b]) == Set(["b", "c"]) ? 0.95 : 0.1
        }
        let engine = CurationEngine()
        let first = try await engine.curate([photo("a", 80), photo("b", 90), photo("c", 85)]) { sim($0, $1) }
        let second = try await engine.curate([photo("c", 85), photo("a", 80), photo("b", 90)]) { sim($0, $1) }
        XCTAssertEqual(first.clusters.count, 2)
        XCTAssertEqual(second.clusters.count, 2)
        XCTAssertEqual(Set(first.clusters.map { $0.photos.map(\.id).sorted().joined(separator: ",") }),
                       Set(second.clusters.map { $0.photos.map(\.id).sorted().joined(separator: ",") }))
        XCTAssertEqual(Set(first.keepers.map(\.id)), ["b", "c"])
    }

    func testDuplicateIdentifiersFailFast() async {
        do {
            _ = try await CurationEngine().curate([photo("x", 80), photo("x", 90)]) { _, _ in 1 }
            XCTFail("Expected duplicate identifier error")
        } catch {
            XCTAssertEqual(error as? CurationError, .duplicatePhotoIdentifier("x"))
        }
    }

    func testInvalidSimilarityFailsInsteadOfSilentlySeparating() async {
        do {
            _ = try await CurationEngine().curate([photo("a", 80), photo("b", 90)]) { _, _ in .nan }
            XCTFail("Expected invalid similarity error")
        } catch {
            guard let curationError = error as? CurationError,
                  case .invalidSimilarity = curationError else {
                return XCTFail("Unexpected error: \(error)")
            }
        }
    }

    func testNonFiniteQualityIsClampedToZero() {
        XCTAssertEqual(PhotoCandidate(id: "nan", qualityScore: .nan).qualityScore, 0)
        XCTAssertEqual(PhotoCandidate(id: "inf", qualityScore: .infinity).qualityScore, 0)
    }

    func testQualityScoresAreClampedToRange() {
        XCTAssertEqual(photo("low", -10).qualityScore, 0)
        XCTAssertEqual(photo("high", 150).qualityScore, 100)
    }

    func testClusterWithNoPassingPhotoHasNoKeeper() async throws {
        let result = try await CurationEngine().curate([photo("a", 60), photo("b", 69)]) { _, _ in 0.9 }
        XCTAssertTrue(result.keepers.isEmpty)
        XCTAssertEqual(result.review.first?.photos.map(\.id), ["b", "a"])
    }

    func testReviewContainsClusterAlternativesEvenWhenBestTakePasses() async throws {
        let result = try await CurationEngine().curate([photo("a", 95), photo("b", 82)]) { _, _ in 0.99 }
        XCTAssertEqual(result.keepers.map(\.id), ["a"])
        XCTAssertEqual(result.review.count, 1)
        XCTAssertEqual(result.review[0].photos.map(\.id), ["a", "b"])
    }


    func testHigherScoringRejectedPhotoCannotBecomeBestTake() async throws {
        let input = [
            PhotoCandidate(id: "blurry", qualityScore: 98, rejectionReason: .blurry),
            PhotoCandidate(id: "usable", qualityScore: 82)
        ]
        let result = try await CurationEngine().curate(input) { _, _ in 0.95 }
        XCTAssertEqual(result.keepers.map(\.id), ["usable"])
        XCTAssertEqual(result.clusters.first?.photos.first?.id, "blurry")
    }

    func testAnalysisFailureNeverBecomesKeeper() async throws {
        let failed = PhotoCandidate(id: "failed", qualityScore: 100, rejectionReason: .analysisFailed)
        let result = try await CurationEngine().curate([failed]) { _, _ in 0 }
        XCTAssertTrue(result.keepers.isEmpty)
        XCTAssertEqual(result.review.count, 1)
    }

    func testLargeInputProducesEveryPhotoExactlyOnce() async throws {
        let input = (0..<120).map { photo("p\($0)", Double($0 % 101)) }
        let result = try await CurationEngine().curate(input) { a, b in
            let ai = Int(a.dropFirst()) ?? 0
            let bi = Int(b.dropFirst()) ?? 0
            return ai / 10 == bi / 10 ? 0.95 : 0.1
        }
        let ids = result.clusters.flatMap { cluster in cluster.photos.map { $0.id } }
        XCTAssertEqual(ids.count, input.count)
        XCTAssertEqual(Set(ids).count, input.count)
        XCTAssertEqual(result.clusters.count, 12)
    }
}
