# Footage for iOS

Native Swift/SwiftUI implementation foundation for Footage. Android source is unchanged.

## Structure
- `Sources/FootageCore`: platform-independent clustering, quality-threshold selection, and review state.
- `Sources/FootageiOS`: SwiftUI gallery and Photos framework access.
- `Tests/FootageCoreTests`: automated core tests.
- `TEST_PLAN.md`: device, UI, privacy, performance, and regression test matrix.

## Rules implemented
- Similarity grouping happens before quality ranking.
- Photos in each cluster are sorted by quality score, highest first.
- Only the top photo from a cluster can be a Best Take.
- Best Take requires a score strictly greater than 70.
- Cluster alternatives remain available in Review.
- Rejection is an app-level reversible decision. It does not delete the original.
- Permanent deletion is a separate explicit Photos operation.

## Build
Open this package in Xcode on macOS, or add it to an iOS app project. The package targets iOS 17+. Run the `FootageCoreTests` test target in Xcode.

## Important model gap
No validated iOS-compatible aesthetic quality model is bundled. `PhotoQualityScoring` is an explicit integration seam; `UnavailableQualityScorer` fails closed instead of generating misleading scores. The Android model/runtime must be identified, licensed, converted if necessary, and validated on an iPhone dataset before Best Take scoring can be enabled.
