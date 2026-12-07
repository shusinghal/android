# Footage for iOS

Native SwiftUI implementation for the current Android development baseline. All iOS work is isolated under `ios/`; Android source and assets are not modified.

## Implemented
- Native Photos access with full/limited/denied authorization states.
- Adaptive SwiftUI gallery and Keepers / Review / Rejected results views.
- Reversible app-level reject/restore state stored locally; no automatic deletion of originals.
- Two-pass curation: score/extract image features first, then similarity clustering, then Best Take selection.
- Complete-link clustering guard ported from Android. A proposed merge is accepted only when every cross-cluster pair meets the configured affinity threshold (0.48).
- Best Take requires a score strictly greater than 70/100 and an eligible rejection state.
- Highest score first within each cluster; non-best alternatives remain available in Review.
- NIMA aesthetic, MobileNetV3 visual embedding, and MobileFaceNet identity inference using the same TFLite model assets already present in Android.
- Vision face rectangles and scene classifications replace Android ML Kit calls where a direct iOS equivalent is not available.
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
- Android object detection and Gemini Nano descriptions are not yet ported. Vision scene labels and face rectangles are used; non-face object bounds and generated descriptions remain to be implemented.
- Timeline, album browsing, maps, profile, video workflows, favorites, and EXIF metadata operations are not yet ported. The current app shell is the photo gallery plus curation results.
- TFLite inference currently uses the LiteRT Swift `TensorFlowLite` interpreter product on CPU. Metal/Core ML acceleration and memory/performance tuning require physical-device profiling.
- Model tensor dimensions and preprocessing are checked at initialization, but model parity and score correlation still require a labeled Android/iPhone comparison set.
- iOS cannot physically validate a foldable iPhone because Apple has not released one. Layouts use adaptive SwiftUI grids, Dynamic Type, and available width rather than device-model assumptions; future foldable-style narrow and wide windows are included in the test plan.

## Privacy
Photo access is read-only during analysis. Photo bytes, thumbnails, embeddings, and metadata are processed locally. Reject/restore changes only Footage's local review state. Permanent deletion is a separate Photos operation and is never triggered by analysis.
