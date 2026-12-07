import Foundation
import Photos
import UIKit
import Combine

public enum PhotoAccessLevel: Sendable {
    case full
    case limited
    case denied
    case restricted
    case notDetermined
}

@MainActor
public final class PhotoLibraryAccess: ObservableObject {
    @Published public private(set) var accessLevel: PhotoAccessLevel = .notDetermined
    @Published public private(set) var assets: [PHAsset] = []

    public init() {
        refreshAuthorization()
    }

    public func refreshAuthorization() {
        let status = PHPhotoLibrary.authorizationStatus(for: .readWrite)
        switch status {
        case .authorized: accessLevel = .full
        case .limited: accessLevel = .limited
        case .denied: accessLevel = .denied
        case .restricted: accessLevel = .restricted
        case .notDetermined: accessLevel = .notDetermined
        @unknown default: accessLevel = .denied
        }
        if status == .authorized || status == .limited {
            fetchAssets()
        } else {
            assets = []
        }
    }

    public func requestAccess() async {
        _ = await PHPhotoLibrary.requestAuthorization(for: .readWrite)
        refreshAuthorization()
    }

    public func fetchAssets() {
        guard accessLevel == .full || accessLevel == .limited else {
            assets = []
            return
        }
        let options = PHFetchOptions()
        options.sortDescriptors = [NSSortDescriptor(key: "creationDate", ascending: false)]
        let result = PHAsset.fetchAssets(with: .image, options: options)
        var fetched: [PHAsset] = []
        result.enumerateObjects { asset, _, _ in fetched.append(asset) }
        assets = fetched
    }

    public func requestThumbnail(for asset: PHAsset, targetSize: CGSize) async -> UIImage? {
        await withCheckedContinuation { continuation in
            let options = PHImageRequestOptions()
            options.deliveryMode = .opportunistic
            options.resizeMode = .fast
            options.isNetworkAccessAllowed = false
            PHImageManager.default().requestImage(
                for: asset,
                targetSize: targetSize,
                contentMode: .aspectFill,
                options: options
            ) { image, info in
                if (info?[PHImageResultIsDegradedKey] as? Bool) == true { return }
                continuation.resume(returning: image)
            }
        }
    }

    /// Destructive deletion is explicit and delegated to Photos' authorization flow.
    public func permanentlyDelete(_ asset: PHAsset) async throws {
        try await PHPhotoLibrary.shared().performChanges {
            PHAssetChangeRequest.deleteAssets([asset] as NSArray)
        }
        fetchAssets()
    }

    public func presentLimitedLibraryPicker(from viewController: UIViewController) {
        PHPhotoLibrary.shared().presentLimitedLibraryPicker(from: viewController)
    }
}
