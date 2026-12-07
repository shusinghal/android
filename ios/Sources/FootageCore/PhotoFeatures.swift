import Foundation

public struct PhotoFeatures: Sendable {
    public let semanticLabels: Set<String>
    public let backgroundSignature: [Float]
    public let fullSignature: [Float]
    public let visualEmbedding: [Float]
    public let faceEmbeddings: [[Float]]
    public let hasPortraitSubject: Bool

    public init(
        semanticLabels: Set<String> = [],
        backgroundSignature: [Float],
        fullSignature: [Float],
        visualEmbedding: [Float] = [],
        faceEmbeddings: [[Float]] = [],
        hasPortraitSubject: Bool = false
    ) {
        self.semanticLabels = semanticLabels
        self.backgroundSignature = backgroundSignature
        self.fullSignature = fullSignature
        self.visualEmbedding = visualEmbedding
        self.faceEmbeddings = faceEmbeddings
        self.hasPortraitSubject = hasPortraitSubject
    }
}

/// Direct Swift port of Android's calculateDisentangledAffinity policy.
public enum DisentangledAffinity {
    public static func score(_ first: PhotoFeatures, _ second: PhotoFeatures, deepAnalysis: Bool) -> Double {
        let backgroundSimilarity = histogramIntersection(first.backgroundSignature, second.backgroundSignature)
        let fullSimilarity = histogramIntersection(first.fullSignature, second.fullSignature)

        let firstLabels = Set(first.semanticLabels.filter { !$0.hasPrefix("COLOR_") })
        let secondLabels = Set(second.semanticLabels.filter { !$0.hasPrefix("COLOR_") })
        let unionCount = firstLabels.union(secondLabels).count
        let labelSimilarity = unionCount == 0
            ? 0
            : Double(firstLabels.intersection(secondLabels).count) / Double(unionCount)

        let sceneSimilarity = max(backgroundSimilarity, max(fullSimilarity, fullSimilarity * 0.5 + labelSimilarity * 0.5))
        var identitySimilarity = 0.0
        if deepAnalysis, !first.faceEmbeddings.isEmpty, !second.faceEmbeddings.isEmpty {
            for firstFace in first.faceEmbeddings {
                for secondFace in second.faceEmbeddings {
                    identitySimilarity = max(identitySimilarity, cosine(firstFace, secondFace))
                }
            }
        }

        if first.hasPortraitSubject && second.hasPortraitSubject &&
            identitySimilarity > 0.78 && sceneSimilarity > 0.45 {
            return 0.85
        }
        if first.hasPortraitSubject && second.hasPortraitSubject &&
            identitySimilarity > 0.82 && sceneSimilarity < 0.30 {
            return 0.15
        }

        let visualSimilarity = deepAnalysis && !first.visualEmbedding.isEmpty
            ? cosine(first.visualEmbedding, second.visualEmbedding)
            : sceneSimilarity
        return min(1, max(0, visualSimilarity * 0.7 + sceneSimilarity * 0.3))
    }

    private static func histogramIntersection(_ first: [Float], _ second: [Float]) -> Double {
        guard first.count == 32, second.count == 32 else { return 0 }
        let intersection = zip(first, second).reduce(0.0) { $0 + Double(min($1.0, $1.1)) }
        return intersection / 3
    }

    private static func cosine(_ first: [Float], _ second: [Float]) -> Double {
        guard !first.isEmpty, first.count == second.count else { return 0 }
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for index in first.indices {
            let a = Double(first[index])
            let b = Double(second[index])
            dot += a * b
            normA += a * a
            normB += b * b
        }
        let denominator = sqrt(normA) * sqrt(normB)
        return denominator > 0 ? dot / denominator : 0
    }
}
