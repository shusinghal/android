# Footage — Delivery Phases

**Purpose:** Sequence work toward a reliable public release. Phase completion requires evidence, not merely code being present.

## Phase 0 — Establish a trustworthy baseline
- Confirm target branch and commit.
- Build and run the current app without modifying behavior.
- Inventory modules, dependencies, data models, AI integration, and test coverage.
- Reproduce known defects and capture logs/screenshots.
- Record current behavior and known limitations.

**Exit criteria:** reproducible baseline, verified architecture map, prioritized defect list.

## Phase 1 — Core app reliability
- Fix crashes, broken navigation, dead controls, and incorrect loading/error states.
- Verify media indexing, pagination, permission handling, and refresh behavior.
- Verify cluster selection and manual Best Take state.
- Verify safe deletion and recovery behavior on supported Android versions.

**Exit criteria:** primary journeys work repeatedly on physical devices; no known data-loss path.

## Phase 2 — Context-first image understanding
- Verify actual Gemini Nano/AICore integration and runtime capability checks.
- Define and version a structured semantic schema.
- Produce a detailed, grounded paragraph plus structured JSON for each image.
- Persist results and provenance; expose them in the enlarged-image Details UI.
- Handle unavailable model, partial response, parse failure, cancellation, and retry.
- Confirm whether any supported alternative provider is genuinely distributable; do not assume model download is possible.

**Exit criteria:** representative photos produce useful descriptions and valid structured data; results survive restart; failure states are honest and recoverable.

## Phase 3 — Similar-moment grouping and comparison
- Evaluate clusters against diverse real-world photo sets.
- Prevent unrelated subjects/moments from being merged.
- Compare semantic context and meaningful composition differences before technical quality.
- Keep technical metrics as a second-stage comparison.
- Add regression datasets/tests for animals, people, objects, indoor/outdoor scenes, lighting, and burst sequences.

**Exit criteria:** grouping is coherent and a human reviewer agrees with the majority of Best Take decisions in a documented test set.

## Phase 4 — Best Take decision quality
- Centralize score components, thresholds, and confidence handling.
- Enforce one recommended winner per group when a candidate qualifies.
- Avoid forced winners for low-quality or ambiguous groups.
- Verify blink/closed-eye and severe-blur safeguards.
- Verify manual override persistence and visible selection state.

**Exit criteria:** deterministic, tested, explainable recommendations; manual choices always win.

## Phase 5 — UX, performance, and device compatibility
- Refine cluster/grid, enlarged image, Details, and action flows.
- Fix theme contrast, progress indicators, overflow, and control placement.
- Measure indexing/inference time, memory use, battery impact, and cancellation.
- Test model availability and behavior across supported devices/OS versions.
- Verify no network dependency is introduced for private photo analysis.

**Exit criteria:** stable performance on the declared minimum supported device profile and clear behavior on unsupported devices.

## Phase 6 — Release readiness
- Run clean build, unit tests, instrumentation tests, lint, and dependency/security review.
- Complete a manual end-to-end test matrix on physical devices.
- Verify Play Store declarations, privacy disclosures, permissions, screenshots, and listing claims.
- Run closed testing and triage feedback.
- Prepare rollback and data migration safeguards.

**Exit criteria:** all P0 journeys pass; no critical/high-severity defects remain; store claims match actual behavior.

## Working agreement
Work one phase and one clearly bounded issue at a time. Do not begin a later phase while a blocking P0 defect remains unresolved. Update this file when scope or exit criteria change.
