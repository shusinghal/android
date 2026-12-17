# Footage — Project Memory and Decision Log

This file is the durable project-level record. Keep it factual, concise, and current. Add dated decisions; do not silently rewrite history.

## Product identity
- Name: **Footage** (formerly MemoryCurator).
- Android photo-curation app focused on finding the strongest image among similar shots.
- Initial release positioning: free, private/on-device, no ads, no payments, no subscription.
- Video processing is out of scope for the initial release.

## User problem and product intent
People take many similar photos during events, trips, and everyday moments. Comparing them manually is tedious. Footage should identify a strong Best Take and make reviewing the rest faster and safer.

The goal is not daily engagement. Footage should be a dependable utility people remember when they need to curate photos.

## Recorded product decisions
- Context and subject understanding comes before technical image-quality comparison.
- Gemini Nano / on-device AI is the intended primary route for semantic image understanding where supported.
- Store both a readable paragraph and structured JSON for each analyzed image.
- Show the description and structured details on the enlarged-image review surface, accessible below Print.
- Keep detailed analysis out of the main grid; use Details for manual inspection.
- Prefer minimal labels and low decision burden.
- Similar-moment groups should normally have one Best Take, only when the candidate clears the working 0.70 threshold.
- Manual Best Take selection must be visually obvious and must override the automatic result.
- Safe deletion is a top priority.
- EXIF metadata has been explored for portability/recovery of score data, but must not be the sole source of truth without verified write/read behavior.

## Known implementation context (historical; verify before relying on it)
- Repository: `shusinghal/android`.
- Relevant branches previously used: `footage-usability-fixes-20261205` and `footage-context-first-android`.
- Previously reported stack includes Kotlin, Jetpack Compose / Material 3, Room, Paging 3, ML Kit, LiteRT, and Gemini Nano/AICore exploration.
- Previously reported validation on the context-first branch included successful clean build, debug compilation, unit tests, and lint. These results apply only to the commit tested at that time; rerun after changes.
- Test devices previously mentioned: Samsung Galaxy S24 FE and Galaxy S25 FE. Model availability is device/provider dependent.

## Known defects / investigation items from prior work
- Gemini Nano output appeared as a few words or object labels instead of a complete description of composition and context.
- Details UI showed generic object labels and a message that structured semantic fields were unavailable, including on photos expected to have been analyzed.
- Need to trace the complete path: prompt -> inference response -> parsing -> persistence -> readback -> Details UI.
- Verify whether the app invokes the intended Nano API/provider and whether the requested output schema is supported.
- Verify model readiness and actual distribution constraints. A manifest declaration alone does not install or guarantee a model; do not assume a downloadable library fallback.
- Previously reported UI issues include analyzing/progress bar contrast and overflow/three-dot placement.
- Earlier curation issues included inconsistent Best Take indicators, multiple candidates marked Best Take, and selection/deletion behavior requiring regression tests.

## Collaboration preferences
- For discussion or code-review requests, inspect and explain; do not modify files.
- For implementation requests, inspect current code first and make only scoped, reversible changes.
- Avoid unrelated refactoring and unnecessary test reruns.
- Report exact files changed, tests actually run, results, and unverified areas.
- Be direct and evidence-based. Do not claim a fix or test result without verification.

## Update protocol
For each material product or architecture decision, append:
- Date
- Decision
- Reason
- Consequences / follow-up

For implementation milestones, record the branch and commit SHA, test evidence, and known limitations. Remove obsolete items only when their resolution is verified; move them to a resolved section rather than erasing useful history.

## Decision log
_No new decisions recorded in this initial documentation commit._
