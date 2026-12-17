# Footage — Architecture

**Status:** Architecture intent and known constraints. Verify implementation details against source before refactoring.

## 1. Architectural goals
- Android-native, on-device photo curation.
- Keep photo bytes and analysis local.
- Separate indexing, grouping, AI analysis, scoring, persistence, and presentation.
- Make AI/model failures non-fatal to browsing and manual curation.
- Persist versioned results so inference can be reused and selectively invalidated.

## 2. High-level flow
```
Android MediaStore
      |
      v
Photo indexing / metadata
      |
      v
Similarity grouping
      |
      v
Context-first image analysis (Gemini Nano when supported)
      |
      +----> structured semantic result
      |             |
      |             v
      |       local persistence
      |             |
      v             v
Technical quality analysis --> comparison / Best Take decision
                                  |
                                  v
                         Curation UI / Details
                                  |
                                  v
                      Explicit user keep/delete action
```

This is a logical flow, not a claim that the current code follows these exact module boundaries.

## 3. Known technology context
Previously reported project context includes Kotlin/Android, Jetpack Compose with Material 3, Room, Paging 3, ML Kit, LiteRT, and Gemini Nano / Android AICore exploration. The current dependency graph, module names, and actual call paths must be verified in the repository before changes are made.

The app has been tested on Samsung devices, including Galaxy S24 FE and S25 FE. Device/model availability is not universal and must be checked at runtime.

## 4. Suggested responsibility boundaries
- **Media repository:** reads media metadata and content through Android-supported APIs; handles permission changes and stable identifiers.
- **Indexer:** discovers new, changed, and removed media without blocking the UI.
- **Similarity engine:** forms coherent groups; grouping must not rely only on broad object labels.
- **AI analysis provider:** exposes capability detection, model readiness, inference, cancellation, and typed errors behind an interface.
- **Analysis parser/validator:** validates structured output, handles malformed or partial responses, and enforces schema/version rules.
- **Scoring/comparison engine:** compares semantic relevance first, then technical attributes; produces a traceable decision.
- **Persistence layer:** stores image analysis, score, group membership, manual overrides, and version metadata.
- **Presentation layer:** renders loading, ready, unavailable, error, empty, and manual-review states.
- **Media action layer:** requests user-authorized deletion through Android APIs; never silently deletes.

## 5. Gemini Nano integration requirements
- Treat Gemini Nano availability as a runtime capability, not a guaranteed OS-wide feature.
- Detect the actual supported API/provider and readiness state before inference.
- Do not assume that adding a manifest declaration makes a model available.
- Do not silently download a model or bundle a model library unless the relevant distribution/API explicitly supports that delivery path and licensing, size, and compatibility are verified.
- Keep the AI provider replaceable; an unavailable provider must not break the gallery.
- Request a detailed, image-grounded description and structured output with explicit schema.
- Validate output. A short caption or keyword list is not equivalent to the required detailed description.
- Record model/provider and prompt/schema versions so results can be diagnosed and refreshed.
- Distinguish unavailable, downloading/preparing, inference failure, timeout/cancelled, invalid output, and persistence failure.

## 6. Persistence
Persist, at minimum:
- Stable media identifier and the media version/fingerprint used for analysis.
- Natural-language description.
- Structured semantic JSON.
- Analysis status and timestamp.
- Provider/model identifier and schema/prompt version.
- Technical metrics and final score, separately from semantic analysis.
- Group identifier and Best Take decision.
- Manual override state, separately from the automatic decision.

Do not treat EXIF UserComment as the only authoritative database. If EXIF is used for portability or recovery, version and validate its payload, handle write restrictions, and retain a recoverable local source of truth. Avoid overwriting unrelated metadata.

## 7. Failure and fallback behavior
- AI unavailable: allow browsing and manual curation; clearly identify analysis as unavailable.
- AI returns incomplete output: preserve valid fields, mark the result partial, and do not claim structured analysis is complete.
- Parser/schema failure: retain diagnostics and allow retry; never render raw malformed JSON as trusted data.
- Analysis interrupted: resume or retry without corrupting existing valid data.
- Media permission revoked or item removed: handle gracefully without crashing.
- No fallback may fabricate semantic descriptions. A technical-only result must be labelled as such.

## 8. Performance and privacy
- Run expensive work off the main thread.
- Bound concurrency and memory use; decode images at appropriate sizes.
- Support cancellation and avoid duplicate inference for the same unchanged image/version.
- Keep image data and derived semantic data on device unless the user explicitly authorizes otherwise.
- Do not introduce analytics, tracking, ads, or remote image uploads without a deliberate product decision.

## 9. Architecture verification checklist
Before modifying implementation, trace the real code for: media indexing entry point; grouping algorithm; AI provider and readiness checks; prompt construction; response parsing; persistence read/write; score calculation; Best Take selection; Details UI data source; deletion path; and relevant tests. Update this document when verified architecture differs from this intent.
