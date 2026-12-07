# Footage for iOS

Native SwiftUI implementation for the current Android development baseline. All iOS work is isolated under `ios/`; Android source and assets are not modified.

## Implemented
- Native Photos access with full/limited/denied authorization states and foreground refresh.
- Adaptive SwiftUI navigation for Timeline, Maps, Albums, Photos, and Profile.
- Date-grouped timeline, Photos albums/smart albums, and on-device location buckets.
- Group-level Best Takes analysis from the full library, timeline days, albums, and location groups.
- Adaptive grids, orientation support, Dynamic Type-aware sizing, and iPhone/iPad layouts.
- Reversible app-level reject/restore state stored locally; no automatic deletion of originals.
- Two-pass curation: score/extract image features first, then similarity clustering, then Best Take selection.
- Complete-link clustering guard ported from Android. A proposed merge is accepted only when every cross-cluster pair meets the configured affinity threshold (0.48).
- Best Take requires a score strictly greater than 70/100 and an eligible rejection state.
- Highest score first within each cluster; non-best alternatives remain available in Review. Rejecting a Best Take promotes the next eligible photo above 70.
- NIMA aesthetic, MobileNetV3 visual embedding, and MobileFaceNet identity inference using the same TFLite model assets already present in Android.
- Native Vision face detection, image classification, and objectness-based saliency provide face, scene-label, and subject-region signals. Vision does not expose ML Kit's smile/eye-open probabilities; the existing fallback remains explicit.
- Core unit tests and a comprehensive device/regression test plan.

## Build setup
Requires macOS, Xcode 15+, and XcodeGen.

From the repository root:
```sh
cd ios
xcodegen generate
open Footage.xcodeproj
```
XcodeGen creates the app target from `App/`, `Sources/FootageCore/`, and `Sources/FootageiOS/`, and links LiteRT-Swift for TFLite inference. The separate Swift package manifest is used for platform-independent core tests. The app target bundles the existing Android model files directly from `app/src/main/assets/models`; the model binaries are not duplicated.

Run the platform-independent tests:
```sh
swift test --package-path ios
```

## Porting differences and remaining work
- Vision does not expose ML Kit's eye-open and smile probabilities. The current scorer uses the Android missing-probability fallback for detected faces (0.7) and does not invent eye-closed or expression detections.
- Generic Android ML Kit object detection is replaced by Vision's on-device objectness saliency regions; this is not label-equivalent to ML Kit object detection. Generated Gemini Nano descriptions are not ported; Vision labels remain the native, on-device fallback.
- Map groups are created from rounded GPS coordinates on-device. Reverse geocoding/place names and map search are not implemented.
- Video workflows, EXIF score writing, and the full onboarding experience are not yet ported.
- TFLite inference currently uses the LiteRT Swift interpreter product on CPU. Deep analysis is gated to devices with at least 8 GB physical RAM, at least 1.5 GB currently available to the app, and no serious/critical thermal pressure. Browsing remains available below this threshold. The 8 GB threshold is a conservative initial release gate and must be validated with Instruments on physical devices before widening support.
- Photo favorites are updated through PhotoKit. Scores, rejection reasons, cluster IDs, Best Take flags, and analysis timestamps are persisted in app-owned JSON under Application Support; original photo files and EXIF blocks are not modified.
- Model tensor dimensions and preprocessing are checked at initialization, but model parity and score correlation still require a labeled Android/iPhone comparison set.
- iOS cannot physically validate a foldable iPhone because Apple has not released one. Layouts use adaptive SwiftUI grids, Dynamic Type, and available width rather than device-model assumptions; future foldable-style narrow and wide windows are included in the test plan.

## Privacy
Photo access is read-only during analysis. Photo bytes, thumbnails, embeddings, GPS coordinates, and metadata are processed locally. Reject/restore changes only Footage's local review state. Permanent deletion is a separate Photos operation and is never triggered by analysis. iCloud-only photos that are not already local are not downloaded by the analysis pipeline.
