# Footage — Engineering and Product Rules

These rules apply to all implementation, debugging, and review work in this repository.

## 1. Change discipline
1. Inspect the current branch, working tree, relevant source, and tests before proposing or making changes.
2. Do not assume old conversation notes describe the current code. Verify against the checked-out source.
3. Do not make unrelated refactors, broad formatting changes, or dependency upgrades while fixing a focused issue.
4. Preserve existing behavior unless the requirement explicitly changes it.
5. Prefer the smallest reversible change that addresses a demonstrated root cause.
6. For discussion/review requests, do not edit files. For implementation requests, state the intended scope before broad changes.
7. Never claim a test passed unless it was actually run and its result observed.
8. Do not overwrite user changes or force-push. Preserve the user's branch and commit history.

## 2. Product invariants
- Privacy-first; photo analysis remains on device.
- Initial release remains free, without ads, payments, or subscriptions.
- No automatic permanent deletion.
- User manual Best Take selection overrides automation.
- Never mark multiple images as Best Take in the same similar-moment group unless the product requirement explicitly changes.
- Do not recommend a winner below the configured threshold.
- Context/subject relevance comes before technical quality.
- Uncertainty must be represented honestly; do not invent visual details.

## 3. AI analysis rules
- A detailed paragraph is required; a handful of object labels is not a detailed description.
- Structured JSON and readable paragraph are complementary outputs and must describe the same image.
- Validate JSON against an explicit, versioned schema.
- Do not treat a missing field as evidence that a feature is disabled or that the photo was not analyzed.
- Keep AI unavailable, not-ready, failed, partial, and successful states distinct.
- Never claim Gemini Nano can be downloaded as a generic library unless the platform/provider explicitly supports that route.
- Do not use a weaker fallback as if it were equivalent to Nano analysis. Clearly identify fallback provenance and capability.
- Do not re-run analysis on every screen render. Use persisted, version-aware results.

## 4. Scoring and grouping rules
- Semantic/context comparison precedes technical comparison.
- Similarity groups must represent the same moment or a genuinely comparable set, not merely images sharing a generic object label.
- Technical metrics are supporting evidence, not the sole definition of a good photograph.
- A closed-eye/blink safeguard must not be inferred from weak evidence; use confidence and test coverage.
- Preserve safeguards for severe blur/low sharpness unless an explicitly reviewed rule changes them.
- Thresholds and weights must be centralized, documented, and covered by tests.
- Manual selection must update every relevant UI indicator and persist across reloads.

## 5. UI rules
- Keep the primary grid and cluster review low-clutter.
- Do not add visible taxonomies or multiple competing labels without a demonstrated user need.
- Show the selected Best Take with an unambiguous visual treatment.
- Put detailed analysis in the individual photo review/Details surface, not in the crowded grid.
- Every visible control must work or be clearly disabled with an explanation.
- Loading, empty, unavailable, error, and success states must be visually distinct and accessible.
- Use theme-aware colors; do not hardcode white text or low-contrast score colors.
- Keep controls within safe layout bounds; verify overflow, touch targets, and contrast.

## 6. Data and compatibility rules
- Version persisted schemas and migration paths.
- Never assume EXIF writes succeed on every media item/provider.
- Handle Android media permissions and user-confirmed deletion flows correctly for supported API levels.
- Do not remove data or reset user curation state during migrations.
- Avoid storing sensitive or unnecessary personal information.

## 7. Verification rules
For every change, run only the relevant tests first, then required build/lint checks. Add regression tests for the root cause. Device-test behavior that depends on AICore, Gemini Nano, MediaStore, permissions, or system deletion UI. Report exactly what changed, what was tested, what was not tested, and any remaining risk.
