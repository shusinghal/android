# Footage iOS — Test Plan

## Scope and release gates
Tests cover curation logic, Photos permissions, library changes, UI adaptability, accessibility, lifecycle, privacy, and performance. Core tests are automated in `FootageCoreTests`. Photos and device tests require Xcode, simulator/device access, and a seeded photo library. A test is not considered passed merely because its case is documented.

Release blockers: data loss, incorrect best-take selection, duplicate/missing assets, crashes, permission bypass, network transmission of photo data, UI clipping on supported iPhone sizes, or inability to recover an app-level rejection.

## A. Curation engine — automated
1. Empty library returns no clusters, keepers, or review items.
2. One photo above 70 is a keeper.
3. Score exactly 70 does not pass the strict >70 rule.
4. Scores below 70 remain in Review.
5. Similar photos form one cluster before quality ranking.
6. Highest-scoring photo is first in each cluster.
7. Only one best take per similarity cluster enters Keepers.
8. All other members remain available in Review.
9. If every member scores <=70, no keeper is produced.
10. Similarity exactly at configured threshold joins a cluster.
11. Similarity below threshold does not join a cluster.
12. Connected A-B-C similarity chain produces one component independent of input order.
13. Non-similar photos remain separate clusters.
14. Duplicate asset identifiers fail fast.
15. NaN, infinity, and out-of-range quality scores are safely normalized.
16. NaN, infinity, and out-of-range similarity values fail rather than silently altering results.
17. 1,000+ photos complete without losing or duplicating IDs; profile runtime and memory on target devices.
18. Equal scores use deterministic tie-breaking.
19. Missing creation dates do not crash sorting.
20. Repeated runs with identical inputs produce identical results.

## B. Review state — automated
1. Rejecting an item adds it to the rejected set.
2. Restoring an item removes its rejection.
3. Repeated reject/restore operations are idempotent.
4. A Keep decision replaces a previous Reject decision.
5. Restoring an unknown identifier is a no-op.
6. State encodes and decodes without losing decisions.
7. A deleted Photos asset is never represented as restorable by app-only state.

## C. Photos authorization — device/simulator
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

## D. Photo-library correctness
1. Fetch image assets sorted newest first.
2. Videos are excluded from the image-only flow.
3. Live Photos, RAW, HEIC, JPEG, PNG, and edited assets render.
4. iCloud-only asset thumbnail behavior is explicit; no unexpected cellular download.
5. Corrupt/unreadable assets do not crash a batch.
6. Asset deleted externally while visible is handled gracefully.
7. Asset edited externally while visible refreshes its thumbnail.
8. Large libraries load incrementally without blocking the main thread.
9. Limited-library changes refresh the displayed set.
10. App never deletes or moves originals as a side effect of analysis.

## E. Similarity and quality integration
1. Vision feature-print extraction succeeds for supported image formats.
2. Extraction failure is surfaced and does not become a false similarity score.
3. Orientation and mirrored images are handled consistently.
4. Portrait/landscape crops of the same scene are checked against expected behavior.
5. Burst-like near-duplicates cluster together.
6. Different subjects/scenes do not cluster.
7. Model input dimensions, normalization, and output range match the model contract.
8. Quality model unavailable state is visible and does not invent a score.
9. Model inference is deterministic within documented tolerance.
10. Scores are validated against a labeled human-reviewed photo set before release.

## F. Destructive and recovery actions
1. Reject is reversible and does not delete the Photos asset.
2. Restore returns the item to the correct view and ordering.
3. Permanent deletion requires an explicit user action and confirmation.
4. Photos authorization errors are surfaced.
5. Deletion cancellation leaves the asset and app state unchanged.
6. External deletion is reconciled on next refresh.
7. Failed deletion never removes the item from local state.
8. No batch action silently deletes originals.
9. Undo is offered only where the underlying operation is actually reversible.

## G. UI and adaptive layout
Run on the smallest supported iPhone, standard iPhone, Plus/Max-size iPhone, iPhone SE-class compact width where supported by deployment target, and iPad as an additional width stress test.
1. Portrait and landscape.
2. Narrow width, standard width, and large width.
3. Split View and Stage Manager resizing on iPad.
4. Dynamic Type from default through accessibility sizes.
5. Display Zoom.
6. Light and Dark appearance.
7. Reduce Motion and Increase Contrast.
8. VoiceOver navigation order and meaningful labels.
9. Switch Control and keyboard navigation where available.
10. Safe-area, notch, Dynamic Island, and home-indicator insets.
11. No clipped controls, overlapping text, horizontal scrolling, or inaccessible bottom actions.
12. Grid column count adapts to available width; no hard-coded device model checks.
13. Rotation/resizing preserves navigation and selection state.
14. Long localized strings and right-to-left layout.
15. Empty, loading, permission-denied, partial-access, and error states.
16. Foldable-style/flexible displays: test future-compatible narrow-cover and wide-inner window sizes using resizable previews/simulator configurations; Apple has no released foldable iPhone for physical validation.

## H. Performance, memory, and reliability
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

## I. Privacy and security
1. No photo bytes, thumbnails, embeddings, or metadata leave the device.
2. No analytics or crash payload includes photo content or local identifiers.
3. No unnecessary network permission or outbound photo request.
4. App logs do not contain filenames, location metadata, or asset identifiers.
5. Local review-state storage is scoped to the app and handles corruption.
6. App privacy disclosures match actual SDK/network behavior.

## J. Regression and release
1. Timeline, album, grid, viewer, and navigation flows remain consistent.
2. Keepers count matches actual keeper IDs.
3. Review clusters show all non-best alternatives.
4. A photo appears in exactly one cluster.
5. Switching tabs and returning preserves the expected state.
6. Reopening the app restores review decisions.
7. Fresh install, upgrade, and reinstall behavior is documented.
8. Build and unit tests pass on the minimum deployment target and current Xcode toolchain.
9. Run UI automation on at least one compact and one large iPhone simulator.
10. Complete a physical-device pass before TestFlight submission.

## Current implementation limitations
- The Android repository snapshot does not provide a verified, usable aesthetic-quality model contract for iOS. The iOS core therefore accepts an injected scorer and intentionally fails closed when none is configured.
- The current iOS gallery is a Photos-backed browsing foundation. Full albums/timeline navigation, Vision embedding adapter, validated quality-model adapter, persistent review store, and Xcode app project are subsequent implementation tasks.
- Apple has no commercially released foldable iPhone; future foldable-style layouts can be stress-tested with resizable windows, not certified on physical Apple foldable hardware.
