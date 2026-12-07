import SwiftUI
import Photos
import MapKit
import CoreLocation

@MainActor
public struct FootageRootView: View {
    @StateObject private var library: PhotoLibraryAccess
    @Environment(\.scenePhase) private var scenePhase

    public init() {
        _library = StateObject(wrappedValue: PhotoLibraryAccess())
    }

    public var body: some View {
        TabView {
            TimelineLibraryView(library: library)
                .tabItem { Label("Timeline", systemImage: "clock") }
            MapLibraryView(library: library)
                .tabItem { Label("Maps", systemImage: "map") }
            AlbumsLibraryView(library: library)
                .tabItem { Label("Albums", systemImage: "square.stack") }
            AdaptiveGalleryView(library: library)
                .tabItem { Label("Photos", systemImage: "photo.on.rectangle") }
            ProfileSettingsView(library: library)
                .tabItem { Label("Profile", systemImage: "person.crop.circle") }
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { library.refreshAuthorization() }
        }
    }
}

private struct TimelineDay: Identifiable {
    let date: Date
    let photos: [PHAsset]
    var id: Date { date }
}

@MainActor
private struct TimelineLibraryView: View {
    let library: PhotoLibraryAccess

    private var groups: [TimelineDay] {
        let grouped = Dictionary(grouping: library.assets) {
            Calendar.current.startOfDay(for: $0.creationDate ?? .distantPast)
        }
        return grouped.map { TimelineDay(date: $0.key, photos: $0.value) }
            .sorted { $0.date > $1.date }
    }

    var body: some View {
        NavigationStack {
            Group {
                if groups.isEmpty {
                    ContentUnavailableView("No photos yet", systemImage: "photo.on.rectangle")
                } else {
                    List(groups) { group in
                        NavigationLink {
                            PhotoAssetGridView(title: group.date.formatted(date: .long, time: .omitted), assets: group.photos, library: library)
                        } label: {
                            HStack(spacing: 12) {
                                if let first = group.photos.first {
                                    PhotoAssetThumbnail(asset: first, library: library)
                                        .frame(width: 76, height: 76)
                                        .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(group.date.formatted(date: .complete, time: .omitted))
                                        .font(.headline)
                                    Text("\(group.photos.count) photos")
                                        .font(.subheadline)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                            }
                            .padding(.vertical, 4)
                        }
                    }
                    .listStyle(.plain)
                }
            }
            .navigationTitle("Timeline")
        }
    }
}

@MainActor
private struct AlbumsLibraryView: View {
    let library: PhotoLibraryAccess

    var body: some View {
        NavigationStack {
            Group {
                if library.albums.isEmpty {
                    ContentUnavailableView("No albums found", systemImage: "square.stack")
                } else {
                    List(library.albums, id: \.localIdentifier) { collection in
                        NavigationLink {
                            PhotoAssetGridView(
                                title: collection.localizedTitle ?? "Album",
                                assets: library.fetchAssets(in: collection),
                                library: library
                            )
                        } label: {
                            AlbumRow(collection: collection, library: library)
                        }
                    }
                    .listStyle(.plain)
                }
            }
            .navigationTitle("Albums")
        }
    }
}

@MainActor
private struct AlbumRow: View {
    let collection: PHAssetCollection
    let library: PhotoLibraryAccess

    private var photos: [PHAsset] { library.fetchAssets(in: collection) }

    var body: some View {
        HStack(spacing: 12) {
            if let first = photos.first {
                PhotoAssetThumbnail(asset: first, library: library)
                    .frame(width: 76, height: 76)
                    .clipShape(RoundedRectangle(cornerRadius: 10))
            } else {
                RoundedRectangle(cornerRadius: 10)
                    .fill(.quaternary)
                    .frame(width: 76, height: 76)
            }
            VStack(alignment: .leading, spacing: 4) {
                Text(collection.localizedTitle ?? "Untitled album")
                    .font(.headline)
                Text("\(photos.count) photos")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 4)
    }
}

@MainActor
private struct MapLibraryView: View {
    let library: PhotoLibraryAccess
    @State private var cameraPosition: MapCameraPosition = .automatic
    @State private var selectedGroup: MapLocationGroup?

    private var groups: [MapLocationGroup] {
        let located = library.assets.compactMap { asset -> (String, CLLocationCoordinate2D, PHAsset)? in
            guard let location = asset.location else { return nil }
            let latitude = (location.coordinate.latitude * 100).rounded() / 100
            let longitude = (location.coordinate.longitude * 100).rounded() / 100
            let key = String(format: "%.2f,%.2f", latitude, longitude)
            return (key, CLLocationCoordinate2D(latitude: latitude, longitude: longitude), asset)
        }
        let grouped = Dictionary(grouping: located, by: { $0.0 })
        return grouped.map { key, values in
            MapLocationGroup(
                id: key,
                title: "\(values.count) photos",
                coordinate: values[0].1,
                photos: values.map { $0.2 }
            )
        }.sorted { $0.photos.count > $1.photos.count }
    }

    var body: some View {
        NavigationStack {
            Group {
                if groups.isEmpty {
                    ContentUnavailableView(
                        "No location data",
                        systemImage: "map",
                        description: Text("Photos with embedded location data appear here.")
                    )
                } else {
                    Map(position: $cameraPosition) {
                        ForEach(groups) { group in
                            Annotation(group.title, coordinate: group.coordinate, anchor: .bottom) {
                                Button {
                                    selectedGroup = group
                                } label: {
                                    Image(systemName: "mappin.circle.fill")
                                        .font(.title)
                                        .foregroundStyle(.red)
                                        .background(.white, in: Circle())
                                }
                                .accessibilityLabel(group.title)
                            }
                        }
                    }
                    .mapControls {
                        MapCompass()
                        MapScaleView()
                    }
                }
            }
            .navigationTitle("Maps")
            .sheet(item: $selectedGroup) { group in
                NavigationStack {
                    PhotoAssetGridView(title: group.title, assets: group.photos, library: library)
                }
            }
        }
    }
}

private struct MapLocationGroup: Identifiable {
    let id: String
    let title: String
    let coordinate: CLLocationCoordinate2D
    let photos: [PHAsset]
}

@MainActor
private struct ProfileSettingsView: View {
    let library: PhotoLibraryAccess
    @AppStorage("footage.deepAnalysis") private var deepAnalysis = false

    var body: some View {
        NavigationStack {
            Form {
                Section("AI analysis") {
                    Toggle("Deep analysis", isOn: $deepAnalysis)
                    Text(deepAnalysis
                         ? "Uses NIMA, MobileNetV3, and FaceNet for deeper on-device analysis."
                         : "Uses fast technical and visual checks. Deep models are not run.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
                Section("Privacy") {
                    Label("Photo analysis runs on this device", systemImage: "lock.shield")
                    Text("Reject and restore actions change Footage's local review state. They do not delete original photos.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }
                Section("Photo library") {
                    LabeledContent("Access", value: accessLabel)
                    LabeledContent("Photos available", value: "\(library.assets.count)")
                    LabeledContent("Albums", value: "\(library.albums.count)")
                }
                Section("About") {
                    LabeledContent("Footage", value: "iOS")
                    LabeledContent("Minimum iOS", value: "17")
                }
            }
            .navigationTitle("Profile")
        }
    }

    private var accessLabel: String {
        switch library.accessLevel {
        case .full: "Full access"
        case .limited: "Limited access"
        case .denied: "Denied"
        case .restricted: "Restricted"
        case .notDetermined: "Not requested"
        }
    }
}

@MainActor
private struct PhotoAssetGridView: View {
    let title: String
    let assets: [PHAsset]
    let library: PhotoLibraryAccess
    @AppStorage("footage.deepAnalysis") private var deepAnalysis = false
    @State private var isAnalyzing = false
    @State private var progress = 0
    @State private var session: PhotoCurationSession?
    @State private var showResults = false
    @State private var showError = false
    @State private var errorMessage = ""

    var body: some View {
        ScrollView {
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 112), spacing: 3)], spacing: 3) {
                ForEach(assets, id: \.localIdentifier) { asset in
                    PhotoAssetThumbnail(asset: asset, library: library)
                        .aspectRatio(1, contentMode: .fill)
                        .clipped()
                }
            }
            .padding(3)
        }
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button {
                    Task { await analyzeGroup() }
                } label: {
                    if isAnalyzing { ProgressView() }
                    else { Label("Best Takes", systemImage: "sparkles") }
                }
                .disabled(isAnalyzing || assets.isEmpty)
            }
        }
        .overlay(alignment: .bottom) {
            if isAnalyzing {
                ProgressView("Analyzing \(progress) of \(assets.count)")
                    .padding()
                    .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 12))
                    .padding()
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
    }

    private func analyzeGroup() async {
        guard !isAnalyzing else { return }
        isAnalyzing = true
        progress = 0
        defer { isAnalyzing = false }
        do {
            session = try await PhotoCurationService().analyze(
                assets: assets,
                library: library,
                deepAnalysis: deepAnalysis,
                onProgress: { completed, _ in progress = completed }
            )
            showResults = true
        } catch {
            errorMessage = error.localizedDescription
            showError = true
        }
    }
}

@MainActor
struct PhotoAssetThumbnail: View {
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
