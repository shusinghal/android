import Foundation
import Photos
import UIKit

@MainActor
public struct PhotoCurationSession {
    public let result: CurationResult
    public let assetsByID: [String: PHAsset]
}

private struct SendableCGImage: @unchecked Sendable {
    let image: CGImage
}

/// Orchestrates the same two-pass pattern as Android: score/extract features,
/// then cluster by disentangled affinity, then select one eligible Best Take.
@MainActor
public final class PhotoCurationService {
    public init() {}

    public func analyze(
        assets: [PHAsset],
        library: PhotoLibraryAccess,
        deepAnalysis: Bool,
        onProgress: @MainActor (Int, Int) -> Void = { _, _ in }
    ) async throws -> PhotoCurationSession {
        let models = try await Task.detached(priority: .userInitiated) {
            try OnDeviceImageModels()
        }.value
        let qualityEvaluator = PhotoQualityEvaluator(models: models)
        let featureExtractor = PhotoFeatureExtractor(models: models)

        var candidates: [PhotoCandidate] = []
        var features: [String: PhotoFeatures] = [:]
        var assetMap: [String: PHAsset] = [:]
        candidates.reserveCapacity(assets.count)

        for (index, asset) in assets.enumerated() {
            let id = asset.localIdentifier
            assetMap[id] = asset
            do {
                guard let image = await library.requestAnalysisImage(for: asset),
                      let cgImage = normalizedCGImage(image) else {
                    throw PhotoCurationError.imageUnavailable(id)
                }
                let sendableImage = SendableCGImage(image: cgImage)
                let output = try await Task.detached(priority: .userInitiated) {
                    let quality = try qualityEvaluator.evaluate(sendableImage.image, deepAnalysis: deepAnalysis)
                    let photoFeatures = try featureExtractor.extractFeatures(from: sendableImage.image, deepAnalysis: deepAnalysis)
                    return (quality, photoFeatures)
                }.value

                candidates.append(PhotoCandidate(
                    id: id,
                    creationDate: asset.creationDate,
                    qualityScore: output.0.score,
                    rejectionReason: output.0.rejectionReason
                ))
                features[id] = output.1
            } catch {
                candidates.append(PhotoCandidate(
                    id: id,
                    creationDate: asset.creationDate,
                    qualityScore: 0,
                    rejectionReason: .analysisFailed
                ))
                features[id] = PhotoFeatures(
                    backgroundSignature: [Float](repeating: 0, count: 32),
                    fullSignature: [Float](repeating: 0, count: 32)
                )
            }
            onProgress(index + 1, assets.count)
        }

        let result = try await CurationEngine().curate(
            candidates,
            features: features,
            deepAnalysis: deepAnalysis
        )
        let metadataStore = try CurationMetadataStore.applicationStore()
        try await metadataStore.save(result)
        return PhotoCurationSession(result: result, assetsByID: assetMap)
    }

    private func normalizedCGImage(_ image: UIImage) -> CGImage? {
        if image.imageOrientation == .up, let cgImage = image.cgImage { return cgImage }
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        return UIGraphicsImageRenderer(size: image.size, format: format).image { _ in
            image.draw(in: CGRect(origin: .zero, size: image.size))
        }.cgImage
    }
}

public enum PhotoCurationError: Error {
    case imageUnavailable(String)
}
