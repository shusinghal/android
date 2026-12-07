import SwiftUI
import Photos
import FootageCore

@MainActor
public struct CurationResultsView: View {
    private let session: PhotoCurationSession
    private let library: PhotoLibraryAccess
    @State private var selectedTab = "Keepers"
    @State private var reviewState = ReviewState()
    @State private var store: ReviewStateStore?

    public init(session: PhotoCurationSession, library: PhotoLibraryAccess) {
        self.session = session
        self.library = library
    }

    public var body: some View {
        NavigationStack {
            VStack(spacing: 12) {
                Picker("Results", selection: $selectedTab) {
                    Text("Keepers (\(visibleKeepers.count))").tag("Keepers")
                    Text("Review (\(visibleReviewCount))").tag("Review")
                    Text("Rejected (\(reviewState.rejectedIDs.count))").tag("Rejected")
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)

                ScrollView {
                    switch selectedTab {
                    case "Keepers":
                        photoGrid(visibleKeepers)
                    case "Review":
                        reviewClusters
                    default:
                        photoGrid(rejectedPhotos)
                    }
                }
            }
            .navigationTitle("Best Takes")
            .navigationBarTitleDisplayMode(.inline)
            .task {
                do {
                    let value = try ReviewStateStore.applicationStore()
                    store = value
                    reviewState = try await value.load()
                } catch {
                    store = nil
                }
            }
        }
    }

    private var visibleKeepers: [PhotoCandidate] {
        session.result.clusters.compactMap { cluster in
            cluster.photos.first {
                $0.isKeeperEligible && $0.qualityScore > 70 && !reviewState.rejectedIDs.contains($0.id)
            }
        }.sorted {
            if $0.qualityScore != $1.qualityScore { return $0.qualityScore > $1.qualityScore }
            return $0.id < $1.id
        }
    }

    private var rejectedPhotos: [PhotoCandidate] {
        session.result.clusters.flatMap(\.photos).filter { reviewState.rejectedIDs.contains($0.id) }
    }

    private var visibleReviewCount: Int {
        session.result.review.reduce(0) { total, cluster in
            total + cluster.photos.filter { !reviewState.rejectedIDs.contains($0.id) }.count
        }
    }

    private var reviewClusters: some View {
        VStack(alignment: .leading, spacing: 18) {
            ForEach(session.result.review) { cluster in
                let visible = cluster.photos.filter { !reviewState.rejectedIDs.contains($0.id) }
                if !visible.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        Text("Similar photos · \(visible.count)")
                            .font(.headline)
                            .padding(.horizontal)
                        photoGrid(visible)
                    }
                }
            }
        }
    }

    private func photoGrid(_ photos: [PhotoCandidate]) -> some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 124), spacing: 8)], spacing: 8) {
            ForEach(photos) { photo in
                if let asset = session.assetsByID[photo.id] {
                    PhotoReviewTile(
                        candidate: photo,
                        asset: asset,
                        library: library,
                        isRejected: reviewState.rejectedIDs.contains(photo.id),
                        onReject: { setDecision(.reject, for: photo.id) },
                        onRestore: { setDecision(.keep, for: photo.id) }
                    )
                }
            }
        }
        .padding(.horizontal, 8)
    }

    private func setDecision(_ decision: ReviewDecision, for id: String) {
        reviewState.set(decision, for: id)
        guard let store else { return }
        let snapshot = reviewState
        Task { try? await store.save(snapshot) }
    }
}

@MainActor
private struct PhotoReviewTile: View {
    let candidate: PhotoCandidate
    let asset: PHAsset
    let library: PhotoLibraryAccess
    let isRejected: Bool
    let onReject: () -> Void
    let onRestore: () -> Void
    @State private var thumbnail: UIImage?

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Group {
                if let thumbnail {
                    Image(uiImage: thumbnail).resizable().scaledToFill()
                } else {
                    Rectangle().fill(.quaternary)
                        .overlay { ProgressView() }
                }
            }
            .frame(maxWidth: .infinity)
            .aspectRatio(1, contentMode: .fit)
            .clipped()
            .clipShape(RoundedRectangle(cornerRadius: 10))

            HStack {
                Text("\(Int(candidate.qualityScore.rounded())) / 100")
                    .font(.caption.weight(.semibold))
                Spacer(minLength: 2)
                if isRejected {
                    Button("Restore", action: onRestore).font(.caption)
                } else {
                    Button("Reject", action: onReject).font(.caption)
                }
            }
        }
        .task(id: asset.localIdentifier) {
            thumbnail = await library.requestThumbnail(for: asset, targetSize: CGSize(width: 420, height: 420))
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel("Photo score \(Int(candidate.qualityScore.rounded())) out of 100")
    }
}
