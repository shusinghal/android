import SwiftUI
import Photos
import FootageCore

@MainActor
public struct AdaptiveGalleryView: View {
    @StateObject private var library = PhotoLibraryAccess()
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @State private var isAnalyzing = false
    @State private var progress = 0
    @State private var progressTotal = 0
    @State private var deepAnalysis = false
    @State private var session: PhotoCurationSession?
    @State private var showResults = false
    @State private var showError = false
    @State private var errorMessage = ""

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
                if library.accessLevel == .full || library.accessLevel == .limited {
                    ToolbarItem(placement: .topBarTrailing) {
                        Menu {
                            Toggle("Deep analysis", isOn: $deepAnalysis)
                            Button("Analyze photos") {
                                Task { await analyzePhotos() }
                            }
                            .disabled(isAnalyzing || library.assets.isEmpty)
                        } label: {
                            if isAnalyzing {
                                ProgressView()
                            } else {
                                Label("Analyze", systemImage: "sparkles")
                            }
                        }
                    }
                    if library.accessLevel == .limited {
                        ToolbarItem(placement: .topBarLeading) {
                            Button("Manage access") { openSettings() }
                        }
                    }
                }
            }
            .overlay(alignment: .bottom) {
                if isAnalyzing {
                    VStack(spacing: 6) {
                        ProgressView(value: Double(progress), total: Double(max(1, progressTotal)))
                        Text("Analyzing \(progress) of \(progressTotal)")
                            .font(.caption)
                    }
                    .padding()
                    .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14))
                    .padding()
                }
            }
        }
        .sheet(isPresented: $showResults) {
            if let session {
                CurationResultsView(session: session, library: library)
            }
        }
        .alert("Analysis failed", isPresented: $showError) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(errorMessage)
        }
        .task { library.refreshAuthorization() }
    }

    private var gallery: some View {
        GeometryReader { geometry in
            let compact = geometry.size.width < 500
            let minimumCellWidth: CGFloat = dynamicTypeSize.isAccessibilitySize
                ? min(180, max(100, geometry.size.width - 6))
                : (compact ? 112 : 150)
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
            Text("Footage analyzes selected photos on this device.")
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

    private func analyzePhotos() async {
        guard !isAnalyzing else { return }
        isAnalyzing = true
        progress = 0
        progressTotal = library.assets.count
        defer { isAnalyzing = false }
        do {
            let service = PhotoCurationService()
            session = try await service.analyze(
                assets: library.assets,
                library: library,
                deepAnalysis: deepAnalysis,
                onProgress: { completed, total in
                    progress = completed
                    progressTotal = total
                }
            )
            showResults = true
        } catch {
            errorMessage = error.localizedDescription
            showError = true
        }
    }

    private func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }
}

@MainActor
private struct AssetThumbnail: View {
    let asset: PHAsset
    let library: PhotoLibraryAccess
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
