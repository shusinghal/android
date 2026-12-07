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
    @Published public private(set) var albums: [PHAssetCollection] = []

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
            albums = []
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
        fetchAlbums()
    }

    public func fetchAlbums() {
        guard accessLevel == .full || accessLevel == .limited else {
            albums = []
            return
        }
        let userAlbums = PHAssetCollection.fetchAssetCollections(with: .album, subtype: .any, options: nil)
        let smartAlbums = PHAssetCollection.fetchAssetCollections(with: .smartAlbum, subtype: .any, options: nil)
        var collections: [PHAssetCollection] = []
        var seen = Set<String>()
        for result in [userAlbums, smartAlbums] {
            result.enumerateObjects { collection, _, _ in
                if seen.insert(collection.localIdentifier).inserted {
                    collections.append(collection)
                }
            }
        }
        albums = collections.sorted {
            ($0.localizedTitle ?? "").localizedCaseInsensitiveCompare($1.localizedTitle ?? "") == .orderedAscending
        }
    }

    public func fetchAssets(in collection: PHAssetCollection) -> [PHAsset] {
        let options = PHFetchOptions()
        options.predicate = NSPredicate(format: "mediaType == %d", PHAssetMediaType.image.rawValue)
        options.sortDescriptors = [NSSortDescriptor(key: "creationDate", ascending: false)]
        let result = PHAsset.fetchAssets(in: collection, options: options)
        var fetched: [PHAsset] = []
        result.enumerateObjects { asset, _, _ in fetched.append(asset) }
        return fetched
    }

    public func requestThumbnail(for asset: PHAsset, targetSize: CGSize) async -> UIImage? {
        await withCheckedContinuation { continuation in
            let options = PHImageRequestOptions()
            options.deliveryMode = .highQualityFormat
            options.resizeMode = .fast
            options.isNetworkAccessAllowed = false
            PHImageManager.default().requestImage(
                for: asset,
                targetSize: targetSize,
                contentMode: .aspectFill,
                options: options
            ) { image, info in
                continuation.resume(returning: image)
            }
        }
    }

    public func requestAnalysisImage(for asset: PHAsset) async -> UIImage? {
        let scale = min(1, min(1920.0 / Double(max(1, asset.pixelWidth)), 1080.0 / Double(max(1, asset.pixelHeight))))
        let targetSize = CGSize(
            width: CGFloat(max(1, Int(Double(asset.pixelWidth) * scale))),
            height: CGFloat(max(1, Int(Double(asset.pixelHeight) * scale)))
        )
        return await withCheckedContinuation { continuation in
            let options = PHImageRequestOptions()
            options.deliveryMode = .highQualityFormat
            options.resizeMode = .exact
            options.isNetworkAccessAllowed = false
            PHImageManager.default().requestImage(
                for: asset,
                targetSize: targetSize,
                contentMode: .aspectFit,
                options: options
            ) { image, _ in
                continuation.resume(returning: image)
            }
        }
    }

    public func setFavorite(_ asset: PHAsset, isFavorite: Bool) async throws {
        try await PHPhotoLibrary.shared().performChanges {
            PHAssetChangeRequest(for: asset).isFavorite = isFavorite
        }
        fetchAssets()
    }

    /// Destructive deletion is explicit and delegated to Photos' authorization flow.
    public func deleteFromPhotos(_ asset: PHAsset) async throws {
        try await PHPhotoLibrary.shared().performChanges {
            PHAssetChangeRequest.deleteAssets([asset] as NSArray)
        }
        fetchAssets()
    }

    public func presentLimitedLibraryPicker(from viewController: UIViewController) {
        PHPhotoLibrary.shared().presentLimitedLibraryPicker(from: viewController)
    }
}
