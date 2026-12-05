---
sessionId: session-261205-090434-u6x4
---

# Requirements

### Scope
- For inspection rules, show **No defect found** → `PASS` and **Defect found** → `FAIL`.
- For approved corrective actions, show **Issue corrected** → `PASS` and **Issue not corrected** → `FAIL`.
- Preserve safety Yes/No and configured hazardous-answer mapping, existing submission safeguards, and one-step presentation.
- Assistance enhancements, new workflow behavior and API changes are outside Current 3.4a.

# Technical Design

### Implementation
`app-frontend/src/pages/workflow/WorkflowPage.tsx` selects labels by pinned rule type and already submits `PASS`/`FAIL`, mapping safety answers separately. Replace only the inspection and approved-action labels, using the existing `useTranslation` pattern and adding English and Dutch strings in `app-frontend/public/locales/en/translation.json` and `app-frontend/public/locales/nl/translation.json`. Preserve unsupported-rule blocking and answer state handling.

Mark Current 3.4a complete in `tasks.md` only after relevant checks pass; retain its existing story and plan links and do not close parent or adjacent tasks.

# Testing

### Validation
Extend `app-frontend/src/pages/workflow/WorkflowPage.test.tsx` to verify each label submits its corresponding outcome with the current revision and cursor, safety Yes/No hazardous mapping remains intact, and supported labels render in English and Dutch. Update existing generic-label assertions and retain coverage for blocked and uncertain submissions. Run the focused Vitest suite and frontend build.

# Delivery Steps

### ✓ Step 1: Present inspection and corrective-action labels
Operators see the agreed localized answer pairs for both non-safety rule types.
- Update `WorkflowPage.tsx` to select the new labels while retaining existing outcome values and safety logic.
- Add English and Dutch workflow translations without changing API contracts.
- Update the existing inspection assertion and verify both rule types render correctly.

### ✓ Step 2: Verify outcome mapping and record completion
Answer submissions and regressions are verified, and Current 3.4a is recorded accurately.
- Extend `WorkflowPage.test.tsx` for both outcomes of each rule type, revision and cursor payloads, safety mapping, and locale rendering.
- Run focused frontend tests and the frontend build; retain existing error and blocked-state coverage.
- Mark only Current 3.4a complete in `tasks.md` when checks pass, preserving its links.