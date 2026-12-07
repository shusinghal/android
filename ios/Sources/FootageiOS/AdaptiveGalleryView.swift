import SwiftUI
import Photos
import FootageCore

@MainActor
public struct AdaptiveGalleryView: View {
    @StateObject private var library = PhotoLibraryAccess()
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    public init() {}

    public var body: some View {
        NavigationStack {
            Group {
                switch library.accessLevel {
                case .full, .limited:
                    gallery
                case .notDetermined:
                    accessPrompt
                case .denied, .restricted:
                    deniedPrompt
                }
            }
            .navigationTitle("Footage")
            .toolbar {
                if library.accessLevel == .limited {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button("Manage access") { openSettings() }
                    }
                }
            }
        }
        .task { library.refreshAuthorization() }
    }

    private var gallery: some View {
        GeometryReader { geometry in
            let compact = geometry.size.width < 500
            let minimumCellWidth: CGFloat = dynamicTypeSize.isAccessibilitySize ? 180 : (compact ? 112 : 150)
            ScrollView {
                LazyVGrid(columns: [GridItem(.adaptive(minimum: minimumCellWidth), spacing: 3)], spacing: 3) {
                    ForEach(library.assets, id: \.localIdentifier) { asset in
                        AssetThumbnail(asset: asset, library: library)
                            .aspectRatio(1, contentMode: .fill)
                            .clipped()
                    }
                }
                .padding(.horizontal, 3)
            }
            .accessibilityIdentifier("photo-grid")
        }
    }

    private var accessPrompt: some View {
        ContentUnavailableView {
            Label("Access your photos", systemImage: "photo.on.rectangle.angled")
        } description: {
            Text("Footage processes photos on this device.")
        } actions: {
            Button("Allow photo access") {
                Task { await library.requestAccess() }
            }.buttonStyle(.borderedProminent)
        }
    }

    private var deniedPrompt: some View {
        ContentUnavailableView(
            "Photo access is off",
            systemImage: "lock",
            description: Text("Enable Photos access in Settings to browse your library.")
        )
    }

    private func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }
}

@MainActor
private struct AssetThumbnail: View {
    let asset: PHAsset
    @ObservedObject var library: PhotoLibraryAccess
    @State private var image: UIImage?

    var body: some View {
        Group {
            if let image {
                Image(uiImage: image).resizable().scaledToFill()
            } else {
                Rectangle().fill(.quaternary)
            }
        }
        .task(id: asset.localIdentifier) {
            image = await library.requestThumbnail(for: asset, targetSize: CGSize(width: 360, height: 360))
        }
        .accessibilityLabel("Photo")
    }
}
