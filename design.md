# Footage — Product and Interaction Design

## 1. Design objective
Make photo curation feel like reviewing a set of moments, not operating an image-analysis dashboard. The interface should minimize decisions while keeping destructive actions safe.

## 2. Information hierarchy
1. **Moment and subject:** what is happening and who/what matters in the photo.
2. **Best Take recommendation:** the strongest candidate for that moment, if confidence/quality is sufficient.
3. **Technical quality:** sharpness, blur, exposure, and other supporting evidence.
4. **Detailed explanation:** available on demand for manual review.

Do not reverse this hierarchy by leading with technical scores or generic object labels.

## 3. Main surfaces
### Photo collection / grid
- Prioritize the photo itself.
- Keep visible metadata and labels minimal.
- Show a clear indication when a photo is the selected Best Take.
- Avoid exposing multiple competing categories or score breakdowns in the grid.

### Similar-moment group review
- Present candidate images in a useful comparison order.
- Show one unambiguous selected-state treatment around the chosen image.
- A manual selection must immediately update the selected indicator and persist.
- Do not show a Best Take recommendation if no candidate qualifies.

### Enlarged photo / image curation
- Keep the image as the primary content.
- Provide a Details entry below the existing Print action, as previously requested.
- Details should support manual inspection of the AI paragraph and structured semantic fields.
- Do not display placeholder claims such as “structured fields unavailable” as if analysis succeeded. Explain the actual state and provide an actionable retry/analysis path when appropriate.
- Keep the overflow/three-dot control positioned consistently and within the safe area.

### Selection and deletion
- Make selected items and action scope explicit.
- Separate selecting rejected items from executing deletion.
- Require an explicit user action for deletion.
- Clearly communicate Android permission/confirmation requirements.

## 4. Best Take visual language
- Use one consistent, high-contrast border or selection treatment.
- The same state must be reflected in the grid, group review, and enlarged view where applicable.
- Do not rely on color alone; use shape, iconography, or text where necessary.
- Ensure score text and progress indicators remain legible in light and dark themes.

## 5. Details content
Recommended display order:
1. **Description:** natural-language paragraph describing subject, action, setting, composition/framing, and lighting.
2. **Subjects and scene:** structured values that are actually present.
3. **Composition and visual cues:** only fields supported by the analysis result.
4. **Analysis status/provenance:** only when useful for explaining unavailable, partial, or outdated analysis.

Avoid dumping raw JSON into the user-facing UI. Render validated fields in a readable form; retain raw structured data for diagnostics or export if needed.

## 6. State design
The UI should distinguish:
- Not analyzed
- Queued / analyzing
- Complete
- Complete with partial fields
- AI unavailable on this device
- Analysis failed
- Results outdated and eligible for re-analysis

Do not use one generic empty state for all of these conditions.

## 7. Accessibility and visual quality
- Maintain readable contrast in both themes.
- Do not hardcode foreground colors that break dynamic themes.
- Use consistent spacing, typography, and touch targets.
- Keep progress and selection indicators visible against varied photo content.
- Verify layouts on compact and large screens and with system font scaling.

## 8. Design change control
Before changing an established flow, identify the user problem and the exact affected screen/state. Prefer targeted changes. Validate with screenshots and physical-device interaction, not compilation alone.
