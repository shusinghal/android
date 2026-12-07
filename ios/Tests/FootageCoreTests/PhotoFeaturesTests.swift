import XCTest
@testable import FootageCore

final class PhotoFeaturesTests: XCTestCase {
    private func histogram(_ value: Float) -> [Float] {
        var values = [Float](repeating: 0, count: 32)
        values[0] = value
        values[16] = value
        values[24] = value
        return values
    }

    func testIdenticalFeatureSignaturesHaveFullSceneAffinity() {
        let a = PhotoFeatures(semanticLabels: ["person", "COLOR_BLUE"], backgroundSignature: histogram(1), fullSignature: histogram(1))
        let b = PhotoFeatures(semanticLabels: ["person", "COLOR_RED"], backgroundSignature: histogram(1), fullSignature: histogram(1))
        XCTAssertEqual(DisentangledAffinity.score(a, b, deepAnalysis: false), 1, accuracy: 0.0001)
    }

    func testColorLabelsDoNotAffectSemanticJaccardSimilarity() {
        let a = PhotoFeatures(semanticLabels: ["COLOR_BLUE"], backgroundSignature: histogram(0), fullSignature: histogram(0))
        let b = PhotoFeatures(semanticLabels: ["COLOR_RED"], backgroundSignature: histogram(0), fullSignature: histogram(0))
        XCTAssertEqual(DisentangledAffinity.score(a, b, deepAnalysis: false), 0, accuracy: 0.0001)
    }

    func testDeepModeUsesMobileNetEmbedding() {
        let a = PhotoFeatures(backgroundSignature: histogram(0), fullSignature: histogram(0), visualEmbedding: [1, 0])
        let b = PhotoFeatures(backgroundSignature: histogram(0), fullSignature: histogram(0), visualEmbedding: [1, 0])
        XCTAssertEqual(DisentangledAffinity.score(a, b, deepAnalysis: true), 0.7, accuracy: 0.0001)
    }

    func testNonDeepModeUsesSceneSignatureInsteadOfEmbedding() {
        let a = PhotoFeatures(backgroundSignature: histogram(1), fullSignature: histogram(1), visualEmbedding: [1, 0])
        let b = PhotoFeatures(backgroundSignature: histogram(1), fullSignature: histogram(1), visualEmbedding: [0, 1])
        XCTAssertEqual(DisentangledAffinity.score(a, b, deepAnalysis: false), 1, accuracy: 0.0001)
    }

    func testSamePersonAndSameSceneGetsPortraitAffinityBoost() {
        let face = [1.0 as Float, 0]
        let a = PhotoFeatures(backgroundSignature: histogram(1), fullSignature: histogram(1), faceEmbeddings: [face], hasPortraitSubject: true)
        let b = PhotoFeatures(backgroundSignature: histogram(1), fullSignature: histogram(1), faceEmbeddings: [face], hasPortraitSubject: true)
        XCTAssertEqual(DisentangledAffinity.score(a, b, deepAnalysis: true), 0.85, accuracy: 0.0001)
    }

    func testSamePersonInDifferentSceneIsSeparated() {
        let face = [1.0 as Float, 0]
        let a = PhotoFeatures(backgroundSignature: histogram(0), fullSignature: histogram(0), faceEmbeddings: [face], hasPortraitSubject: true)
        let b = PhotoFeatures(backgroundSignature: histogram(0), fullSignature: histogram(0), faceEmbeddings: [face], hasPortraitSubject: true)
        // With no scene evidence, the different-place rule wins.
        XCTAssertEqual(DisentangledAffinity.score(a, b, deepAnalysis: true), 0.15, accuracy: 0.0001)
    }

    func testFeatureBasedCurateRejectsMissingFeatures() async {
        let engine = CurationEngine()
        do {
            _ = try await engine.curate(
                [PhotoCandidate(id: "missing", qualityScore: 90)],
                features: [:],
                deepAnalysis: true
            )
            XCTFail("Expected missing feature error")
        } catch {
            XCTAssertEqual(error as? CurationError, .missingFeatures("missing"))
        }
    }
}
