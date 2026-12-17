# Footage — Product Requirements Document

**Status:** Working product definition  
**Platform:** Android (target Android 15 or later; confirm SDK policy against Gradle before changing it)  
**Repository:** `shusinghal/android`

## 1. Product summary
Footage is a privacy-first Android photo-curation app. It helps people identify the strongest photograph from groups of similar shots—especially burst photos and repeated pictures taken during events, trips, and everyday moments—so they can confidently keep, share, or remove images.

The core promise is: **find the best take, make reviewing the rest safer and faster.**

## 2. Problem
After an event or photo session, people may have dozens or hundreds of near-duplicate images. Manually comparing them is tedious. Existing gallery workflows make it difficult to identify the strongest frame and safely remove weaker alternatives.

## 3. Product principles
- On-device and privacy-first: personal photos should not need to leave the device for analysis.
- Free in the initial product: no ads, payments, or subscription.
- Curation before deletion: a recommendation must never silently remove a user's photo.
- Context before technical quality: understand what is happening in the photograph before comparing sharpness and other technical attributes.
- Low decision burden: show a clear Best Take recommendation rather than exposing a taxonomy of scores and labels.
- Explainability: let users inspect the AI's description and reasoning when reviewing an individual image or a disputed selection.

## 4. Target user and primary use case
A person returns from a photo-heavy occasion, opens Footage, reviews groups of similar moments, sees the strongest frame highlighted, checks details when needed, and decides what to keep or delete.

## 5. Core user journeys
1. **Discover:** index accessible device photos and identify likely similar-photo groups.
2. **Understand:** analyze each image's subject, scene, composition, and context.
3. **Compare:** compare images within a group, prioritizing meaningful visual/contextual differences and then technical quality.
4. **Recommend:** identify at most one Best Take for a similar moment when a candidate clears the configured quality threshold.
5. **Review:** allow the user to inspect an enlarged image and its Details, including the generated description and structured semantic data when available.
6. **Act safely:** allow explicit selection and deletion workflows with clear selection state and recoverability consistent with Android's media permissions/trash behavior.

## 6. Product requirements
### P0 — required for a usable release
- Reliable photo indexing and stable image identity.
- Similar-photo grouping that does not mix unrelated subjects or moments.
- Context-first image analysis, using Gemini Nano / supported on-device AI where available.
- Persist analysis results so they can be reused without re-running inference unnecessarily.
- Detailed natural-language image description plus structured semantic data.
- Best Take selection that is deterministic, explainable, and conservative.
- Manual override of the recommended Best Take.
- Clear visual indication of the selected Best Take inside a group.
- Safe, explicit deletion and selection behavior.
- Working navigation and core screens; no dead controls.
- Graceful behavior when on-device AI is unavailable or returns incomplete output.

### P1 — quality and resilience
- Re-analysis when model, prompt, or analysis schema changes.
- Clear progress, failure, and unavailable-model states.
- Efficient background work, cancellation, and retry.
- Diagnostics that help distinguish model availability, inference failure, parsing failure, persistence failure, and UI rendering failure.

## 7. AI output requirements
For each analyzed photo, retain:
- A readable paragraph describing the actual photograph: primary subject, action or pose, environment, framing/composition, lighting, and relevant context.
- Structured semantic fields suitable for comparison, such as subjects, actions, scene, composition, pose/expression where confidently observable, and notable visual attributes.
- Analysis/model/schema version metadata and a clear status.

Descriptions must be grounded in visible evidence. Do not invent identity, relationships, emotions, location, or events. Unknown or uncertain values should be omitted or marked unknown, not guessed.

## 8. Best Take policy
- The configured threshold is currently 0.70 (70/100) as a working product rule; confirm the actual scoring scale and implementation before changing it.
- Only recommend a Best Take when the candidate clears the threshold.
- A similar-moment group should normally have one Best Take, not several.
- Do not force a winner when candidates are effectively tied or all are below threshold.
- A user's manual choice takes precedence over the automatic recommendation and must remain visibly selected.
- Context and subject relevance precede technical scoring. Technical quality must not rescue a semantically wrong or materially different image.

## 9. Non-goals for the initial release
- Cloud photo upload or server-side image analysis.
- Video analysis.
- Social network publishing or automatic posting.
- Automatic permanent deletion.
- Monetization through ads, subscriptions, or in-app purchases.

## 10. Success criteria
- Users can complete a review session without crashes, stuck analysis, or broken navigation.
- Similar groups contain coherent moments and subjects.
- Best Take recommendations are conservative and make sense on manual inspection.
- Descriptions are meaningfully descriptive rather than keyword lists.
- Analysis survives app restart and is not needlessly repeated.
- No photo is deleted without an explicit user action.

## 11. Release gate
Do not describe the app as public-ready until device testing confirms indexing, grouping, analysis, persistence, manual override, selection, deletion, navigation, and recovery from unavailable/failed AI on supported Android versions.
