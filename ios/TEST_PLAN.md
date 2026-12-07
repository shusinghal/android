# Footage iOS — Test Plan

## Scope and release gates
Tests cover curation logic, feature affinity, model tensor contracts, Photos permissions, library changes, timeline/album/map navigation, UI adaptability, accessibility, lifecycle, privacy, and performance. Core tests are automated in `FootageCoreTests`. Photos/model/UI tests require Xcode, simulator/device access, and a seeded photo library. A documented case is not considered passed until executed.

Release blockers: data loss, incorrect Best Take selection, duplicate/missing assets, crashes, permission bypass, photo-data network transmission, UI clipping, or inability to restore an app-level rejection.

## A. Curation engine — automated
1. Empty input returns no clusters, keepers, or review items.
2. One photo above 70 is a keeper.
3. Score exactly 70 does not pass the strict >70 rule.
4. Scores below 70 remain in Review.
5. Similarity grouping runs before quality ranking.
6. Highest-scoring photo is first in each cluster.
7. Only one eligible Best Take per similarity cluster enters Keepers.
8. Rejected candidates (blur, lighting, manual, analysis failure, etc.) cannot become Best Takes even with a higher numeric score.
9. All non-best cluster members remain available in Review.
10. If every member is ineligible or <=70, no keeper is produced.
11. Affinity exactly at 0.48 is accepted.
12. Affinity below 0.48 does not join clusters.
13. Complete-link prevents A-B-C weak chains from merging A and C when their direct affinity is below threshold.
14. Cluster membership is deterministic for equal timestamps and different input ordering.
15. Duplicate asset identifiers fail fast.
16. NaN, infinity, and out-of-range quality values are safely normalized.
17. NaN, infinity, and out-of-range affinity values fail instead of silently altering results.
18. Missing feature records fail explicitly.
19. 1,000+ photos complete without losing or duplicating IDs; profile runtime and memory.
20. Equal scores use deterministic tie-breaking.
21. Missing creation dates do not crash sorting.
22. Repeated runs with identical inputs produce identical results.

## B. Disentangled image affinity — automated
1. Identical 32-bin HSV signatures produce full scene affinity.
2. COLOR_* labels are excluded from semantic Jaccard similarity.
3. Deep mode uses MobileNetV3 cosine similarity.
4. Non-deep mode uses scene signatures rather than MobileNet embeddings.
5. Same-person/same-scene identity rule returns the Android affinity boost.
6. Same-person/different-scene rule separates moments.
7. Missing or mismatched vectors do not crash cosine similarity.
8. Histogram vectors with invalid dimensions do not crash clustering.

## C. Review state and persistence — automated
1. Rejecting an item adds it to the rejected set.
2. Restoring an item removes its rejection.
3. Repeated reject/restore operations are idempotent.
4. A Keep decision replaces a previous Reject decision.
5. Restoring an unknown identifier is a no-op.
6. State encodes and decodes without losing decisions.
7. Missing persistence file loads an empty state.
8. Corrupt persistence data fails explicitly.
9. Save/load round trip preserves all decisions.
10. A Photos asset deleted outside Footage is not represented as restorable by app-only state.

## D. Photos authorization — device/simulator
1. First launch with not-determined permission.
2. Full access granted.
3. Limited access granted with a subset of assets.
4. User changes the limited selection in the system picker.
5. Permission denied.
6. Permission restricted by Screen Time/MDM.
7. Permission changed in Settings while app is backgrounded.
8. App resumes and refreshes authorization and assets.
9. No asset metadata or thumbnails are fetched while access is denied.
10. Empty library and limited library with zero selected items.

## E. Photo-library correctness
1. Fetch image assets sorted newest first.
2. Videos are excluded from the image-only flow.
3. Live Photos, RAW, HEIC, JPEG, PNG, and edited assets render.
4. iCloud-only assets that are not locally available are skipped; analysis must not silently download them.
5. Corrupt/unreadable assets do not crash a batch.
6. Asset deleted externally while visible is handled gracefully.
7. Asset edited externally while visible refreshes its thumbnail.
8. Large libraries load incrementally without blocking the main thread.
9. Limited-library changes refresh the displayed set.
10. Analysis never deletes or moves originals.

## F. Model and image-processing validation
1. NIMA model loads and exposes expected 224x224x3 input and 10-value output.
2. MobileNetV3 model loads and exposes expected 224x224x3 input and 1,280-value output.
3. MobileFaceNet model loads and exposes expected 112x112x3 input and 192-value output.
4. Model loading fails visibly when an asset is missing or tensor dimensions differ.
5. RGB channel order, orientation, resize behavior, and normalization match Android.
6. NIMA expected-value score is compared against Android for the same image corpus.
7. MobileNet embeddings and cosine similarity are compared against Android within documented tolerance.
8. FaceNet crop margin, resize, normalization, and vectors are compared against Android.
9. Vision face boxes and classification labels are checked against representative Android ML Kit outputs.
10. Blur, exposure, night-scene, composition, contrast, color, and brightness components are compared on a labeled image set.
11. Model inference is deterministic within documented tolerance.
12. Failed image inference is marked analysis-failed and never promoted to Keeper.
13. CPU inference memory and latency are profiled before enabling deep analysis by default.

## G. Similarity and Best Take scenarios
1. Burst-like near-duplicates cluster together.
2. Different subjects/scenes remain separate.
3. A-B and B-C similar but A-C dissimilar do not all merge due to complete-link.
4. Similar photos taken at different times can cluster; no hard time cutoff is applied.
5. Same-person/same-scene portraits use identity plus scene affinity.
6. Same person in a different scene remains a separate moment under the Android rule.
7. One score >70 in a cluster yields one Best Take.
8. All scores <=70 yields no Best Take.
9. Rejected highest-scoring photo promotes the next eligible candidate only when its score is >70.
10. Every source photo appears in exactly one cluster.

## H. Timeline, albums, maps, and profile
1. Timeline groups assets by local calendar day and sorts newest first.
2. Day detail opens the correct assets.
3. User albums and supported smart albums display correct image counts.
4. Album detail contains only image assets.
5. Map groups geotagged photos into coordinate buckets.
6. Photos without location metadata do not appear as map markers.
7. Tapping a map marker opens the corresponding photo group.
8. No app backend receives photo GPS metadata; verify MapKit network activity is limited to map tiles for the visible region.
9. Deep analysis preference persists after app restart.
10. Group-level Best Takes from a day, album, or map bucket analyzes only that group's photos.

## I. Destructive and recovery actions
1. Toggle a Photos favorite on and off; confirm the change appears in the system Photos library.
2. Favorite updates fail visibly when Photos write access is unavailable.
3. Reject is reversible and does not delete the Photos asset.
2. Restore returns the item to the correct results view.
3. Rejecting a keeper promotes the next eligible photo above 70 in that cluster.
4. Permanent deletion requires a separate explicit user action and confirmation.
5. Photos authorization errors are surfaced.
6. Deletion cancellation leaves asset and app state unchanged.
7. External deletion is reconciled on next refresh.
8. Failed deletion never removes the item from local state.
9. No batch action silently deletes originals.
10. Undo is offered only where the underlying operation is actually reversible.

## J. UI and adaptive layout
Run on the smallest supported iPhone, standard iPhone, Plus/Max-size iPhone, compact-width iPhone, and iPad as an additional width stress test.
1. Portrait and landscape.
2. Narrow, standard, and large window widths.
3. Split View and Stage Manager resizing on iPad.
4. Dynamic Type from default through accessibility sizes.
5. Display Zoom.
6. Light and Dark appearance.
7. Reduce Motion and Increase Contrast.
8. VoiceOver navigation order and meaningful labels.
9. Switch Control and keyboard navigation where available.
10. Safe-area, notch, Dynamic Island, and home-indicator insets.
11. No clipped controls, overlapping text, horizontal scrolling, or inaccessible bottom actions.
12. Grid column count adapts to available width; no hard-coded device-model checks.
13. Rotation/resizing preserves navigation and selection state.
14. Long localized strings and right-to-left layout.
15. Empty, loading, permission-denied, partial-access, and error states.
16. Foldable-style future displays: test narrow cover-like and wide inner-window sizes using resizable previews/simulator configurations. Apple has no released foldable iPhone for physical validation.

## K. Device support and memory gating
1. Devices reporting less than 8 GB physical RAM can browse but cannot start curation analysis.
2. Analysis is blocked when os_proc_available_memory() reports less than 1.5 GB available to the app.
3. Analysis is blocked during serious or critical thermal state.
4. A device passing the static RAM threshold is still profiled for peak memory, jetsam, and latency; the threshold is not treated as proof of compatibility.
5. Verify the analysis gate re-evaluates at every start rather than caching memory availability.

## L. Performance, memory, and reliability
1. Cold launch and warm launch.
2. Scroll 10,000 thumbnails without sustained memory growth.
3. Rapid scroll does not display stale thumbnails in reused cells.
4. Background/foreground during fetch and inference.
5. Incoming call, low-memory warning, and process termination.
6. Cancellation during a long curation run.
7. Thermal pressure and low battery behavior.
8. No main-thread image decoding or model inference.
9. Bounded concurrent image requests and inference.
10. Measure p50/p95 processing time and peak memory on oldest supported and current devices.

## M. Privacy and security
1. No photo bytes, thumbnails, embeddings, or original GPS metadata are sent to an app backend; MapKit may request map tiles for the visible map region.
2. No analytics or crash payload includes photo content or local identifiers.
3. No network request is made by the photo-analysis pipeline; MapKit tile requests occur only when the Maps tab is displayed.
4. App logs do not contain filenames, location metadata, or asset identifiers.
5. Review-state storage is scoped to the app and handles corruption.
6. App privacy disclosures match actual SDK/network behavior.

## N. Regression and release
1. Keepers count matches keeper IDs after manual rejection.
2. Review clusters show all non-best alternatives.
3. A photo appears in exactly one cluster.
4. Switching tabs and returning preserves expected state.
5. Reopening the app restores review decisions.
6. Fresh install, upgrade, and reinstall behavior is documented.
7. Core unit tests pass on the CI macOS runner.
8. Build the iOS app with the minimum deployment target and current Xcode toolchain.
9. Run UI automation on at least one compact and one large iPhone simulator.
10. Complete a physical-device pass before TestFlight submission.

## Known porting gaps
- Vision does not expose ML Kit eye-open and smile probabilities. The current scorer uses the Android missing-probability fallback for detected faces; it does not infer closed eyes or facial expressions.
- Generic ML Kit object detection is approximated with Vision objectness-based saliency regions, which are not semantically equivalent.
- Gemini Nano descriptions are not ported; Vision classification labels provide a local fallback.
- Map location buckets do not yet have reverse-geocoded place names or search.
- Video workflows, EXIF score writing, and full onboarding are not yet implemented. Curation metadata is stored in the app's Application Support directory, not embedded into original EXIF.
- TFLite inference currently uses the LiteRT Swift interpreter on CPU. Metal/Core ML acceleration and physical-device performance tuning remain.
- Physical foldable-iPhone validation is impossible until Apple releases such hardware.
