---
sessionId: session-261209-164223-14q4
---

# Requirements

### Overview & Goals
The `WorkflowPage.tsx` is the primary, business-critical screen for shop-floor Operators who perform guided device reconditioning. Currently, the file is over 600 lines long, mixing job intake, offline synchronization locks, photo evidence staging, supervisor review, and active rule answering into one monolithic, unstyled component using raw HTML inputs and buttons.

The goal of this design is to:
- Transform the Operator experience into a simple, consistent, high-contrast, touch-friendly workbench UI using Mantine 7 components and design tokens (`brand`, `slate`, `danger`, `warning` palettes).
- Minimize cognitive overload for the Operator by presenting one clear rule at a time with large touch targets, while keeping secondary concerns (evidence links, requirements, lifecycle commands) accessible but out of the way.
- Modularize the monolithic file into pure, single-responsibility components and a robust custom hook (`useWorkflowJob`), while preserving 100% of the existing offline lock, caching, and recovery behaviors.

### Scope
- **In Scope:**
  - Component decomposition of `WorkflowPage.tsx` into modular presentation components under `app-frontend/src/pages/workflow/components/`.
  - Extraction of job state, payload caching, Web Locks (`navigator.locks`), and offline persistence into `useWorkflowJob.ts`.
  - Separation of the device intake and start flow into `WorkflowStartSection.tsx`.
  - Application of Mantine design tokens (colors, typography, radii, spacing) across all workflow UI elements.
  - Full preservation of existing integration and unit test contracts in `WorkflowPage.test.tsx`.
- **Out of Scope:**
  - Changes to the backend REST API or OpenAPI contracts.
  - Altering the underlying state machine transitions, scoring logic, or evidence validation rules.
  - Immediate implementation (this plan is a design proposal only).

### User Stories
- **As an Operator**, I want a clean, touch-friendly interface showing only the current inspection or safety question with oversized buttons, so that I can quickly and accurately enter answers even when working with gloves or tools at my bench.
- **As an Operator**, I want immediate, prominent visual warnings when handling instructions or safety gates require special care, so that I never miss critical safety precautions.
- **As an Operator**, I want secondary actions (like putting the job on hold, requesting technical assistance, or stepping back) clearly separated from the primary answering button, so that I cannot accidentally trigger an unwanted lifecycle change.
- **As a Technician/Supervisor**, I want escalation reviews and repair forms available in dedicated, structured cards without cluttering the basic operator view.
- **As a Frontend Developer**, I want clean separation between business logic/offline locks and UI rendering, so that components are easy to maintain, style, and test independently.

### Functional Requirements
- **Focused Single-Column Layout:** The active job view must present a top-to-bottom layout consisting of:
  1. *Header & Context Bar:* Job ID, device information, lifecycle badge, and reload trigger.
  2. *Safety & Alert Banner:* High-contrast banner displayed whenever safety instructions, handling instructions, or urgent technician escalation states are active.
  3. *Rule Execution Card (Primary Zone):* Section title, rule title, instructions, oversized radio/segmented answer controls, conditional defect/final photo capture, and prominent Submit button.
  4. *Action Bar (Secondary Zone):* Go Back, Request Tech Review, Hold/Resume, Terminate, and Undo commands.
  5. *Collapsible Information Accordion (Tertiary Zone):* Collapsible panels for Evidence Requirements, Evidence Links & Corrections, and Repair History.
- **Offline & Concurrency Resilience:** Full preservation of Web Locks (`navigator.locks`), IndexedDB photo staging, pending start persistence (`START_PENDING`), and pending job upload recovery modes (`abandon`, `investigate`, `acknowledge`).
- **Role-Based Controls:** Technician and Supervisor controls (Review Decision, Repair Resolution, Terminate Justification) must only render for authorized roles.

### Non-Functional Requirements
- **Ergonomics & Touch Targets:** All primary buttons (Yes/No, Pass/Fail, Submit) must have a minimum hit-box height of 48px with clear visual feedback (active/hover states).
- **Consistency:** Use Mantine theme tokens (`brand` primary color, `defaultRadius: 'md'`, standard spacing and typography).
- **Maintainability:** `WorkflowPage.tsx` must act strictly as a layout orchestrator (< 120 lines), delegating state to `useWorkflowJob` and UI to dedicated presentation components.
- **Zero Regressions:** All 1,274 lines of existing tests in `WorkflowPage.test.tsx` must pass without modification to their assertions.

# Technical Design

### Current Implementation
`WorkflowPage.tsx` (603 lines) currently contains:
- Device intake and search state (`deviceTypeId`, `deviceIdentifier`, `availability`, `search`, `intakePhotos`).
- Web Locks synchronization for both job start (`START_PENDING`) and active job photo staging (`restricted-workflow-job-evidence:${id}`).
- IndexedDB photo read/write helpers and error handling (`PhotoError`).
- In-memory configuration payload caching with identity switching (`[user.managedId, org.managedId]`).
- Disposition previewing for final answer evidence requirements.
- Raw HTML form elements (`<input>`, `<select>`, `<textarea>`, `<button>`) with basic Tailwind utility classes.
- Complex lifecycle handling for Escalated review, Repair resolution, and lifecycle commands.

### Key Decisions
- **Focused Single-Column Workbench Layout:** Eliminates split-column distraction. The Operator's attention is focused solely on the current rule, with secondary evidence panels placed in clean, collapsible accordions.
- **Custom Hook State Separation (`useWorkflowJob`):** Extracts all data fetching, payload caching, Web Locks, and error recovery out of the component. This allows the complex logic to remain testable while keeping UI components pure and declarative.
- **Independent Intake Component (`WorkflowStartSection`):** Separates device type search and intake photo staging from the active job workflow. `WorkflowPage` only renders the active workbench when a valid route `jobId` exists.
- **Mantine 7 Design System Integration:** Replaces unstyled HTML elements with Mantine's typed design tokens (`Card`, `Badge`, `Alert`, `Button`, `Accordion`, `ThemeIcon`, `SegmentedControl`).

### Proposed Changes

#### 1. State Management & Hooks (`src/pages/workflow/hooks/`)
- `useWorkflowJob(jobId)`: Custom hook managing:
  - Job state loading and revision tracking (`workflowService.get`).
  - Configuration payload fetching, caching, and retry.
  - Active rule resolution (`currentRule`) and navigation checks (`canGoBack`).
  - Answer previewing (`workflowService.previewAnswer`).
  - Web Locks and pending upload recovery (`retryJob`, `recoverJob`).
  - Dispatching answers, commands, reviews, and repairs.
- `useWorkflowStart()`: Custom hook managing device type search, availability checking, and `START_PENDING` Web Lock execution.

#### 2. Component Hierarchy (`src/pages/workflow/components/`)
- `WorkflowHeader`: Displays Job ID, revision, lifecycle badge (colored by status), device identifier, and a manual reload button.
- `SafetyHandlingBanner`: Renders prominent Mantine `Alert` cards for `handlingInstructions`, safety gate escalations, and urgent technician lists.
- `RuleExecutionCard`: The primary Operator card. Renders:
  - Section display name and Rule title with clear typography.
  - Instruction text with visual emphasis.
  - Touch-friendly, high-contrast answer controls (Yes/No for Safety Gate, Pass/Fail for Inspection Point and Approved Action).
  - Conditional `PhotoCapture` slots (defect photo on FAIL, final photo on completion preview).
  - Prominent "Submit Answer" button with loading/disabled states.
- `LifecycleActionBar`: Grouped secondary actions with clear hierarchy:
  - Operator actions: "Hold / Resume", "Go Back", "Request Technical Review".
  - Technician/Supervisor actions: "Undo" and "Terminate" (with justification input).
- `EscalationReviewCard`: Appears only when `state.lifecycle === 'ESCALATED'` for technicians/supervisors, providing decision dropdown, justification, and final photo capture.
- `RepairResolutionCard`: Appears only when `state.lifecycle === 'IN_REPAIR'` for technicians/supervisors.
- `EvidenceAccordion`: Collapsible container for `EvidenceRequirements`, `EvidenceLinks`, and repair history.
- `PendingUploadRecoveryBanner`: Alert banner shown when an offline upload lock is pending, uncertain, or rejected.
- `WorkflowStartSection`: Standalone intake view shown when no `jobId` is provided.

### File Structure
```text
app-frontend/src/pages/workflow/
├── WorkflowPage.tsx                    # Clean layout orchestrator (< 120 lines)
├── WorkflowPage.test.tsx               # Existing comprehensive test suite
├── EvidenceLinks.tsx                   # (Existing) Evidence links & corrections
├── EvidenceRequirements.tsx            # (Existing) Required evidence checklist
├── PhotoCapture.tsx                    # (Existing) Reusable camera / file upload
├── photoStore.ts                       # (Existing) IndexedDB photo storage
├── hooks/
│   ├── useWorkflowJob.ts               # Core active job state, Web Locks, and actions
│   └── useWorkflowStart.ts             # Intake search, availability, and start lock
└── components/
    ├── WorkflowHeader.tsx              # Job header with status badge and reload
    ├── SafetyHandlingBanner.tsx        # High-contrast safety & handling alerts
    ├── RuleExecutionCard.tsx           # Primary operator rule answering card
    ├── LifecycleActionBar.tsx          # Operator and technician command bar
    ├── EscalationReviewCard.tsx        # Technician escalation resolution form
    ├── RepairResolutionCard.tsx        # Technician repair completion form
    ├── EvidenceAccordion.tsx           # Collapsible evidence and history drawer
    ├── PendingUploadRecoveryBanner.tsx  # Offline sync and recovery actions
    └── WorkflowStartSection.tsx        # Device intake and workflow start form
```

### Architecture Diagram
```mermaid
graph TD
  Router[React Router: /workflow-jobs/:jobId] --> Page[WorkflowPage Container]
  
  subgraph StateManagement[State & Concurrency Layer]
    Page --> Hook[useWorkflowJob Hook]
    Hook --> Svc[workflowService]
    Hook --> Locks[Web Locks API: navigator.locks]
    Hook --> IDB[IndexedDB photoStore]
    Hook --> Cache[Payload In-Memory Cache]
  end

  subgraph Presentation[Pure Presentation Layer]
    Page --> Recovery[PendingUploadRecoveryBanner]
    Page --> Header[WorkflowHeader]
    Page --> Safety[SafetyHandlingBanner]
    Page --> Main[RuleExecutionCard: Answering & Photos]
    Page --> Review[EscalationReviewCard / RepairCard]
    Page --> Actions[LifecycleActionBar: Back / Hold / Review]
    Page --> Accordion[EvidenceAccordion: Links / Req / History]
  end

  subgraph Intake[Intake Flow: /workflow-jobs]
    Page --> Start[WorkflowStartSection]
    Start --> StartHook[useWorkflowStart]
    StartHook --> DevSvc[deviceTypesService]
  end
```

### Data Models / Contracts

#### Hook Contract (`useWorkflowJob`)
```typescript
export interface UseWorkflowJobReturn {
  state: WorkflowJobState | null;
  payload: WorkflowPayload | null;
  currentRule: { section: Section; rule: Rule } | null;
  supported: boolean;
  canGoBack: boolean;
  busy: boolean;
  blocked: boolean;
  error: string;
  urgent: boolean;
  technicians: { status: 'loading' | 'loaded' | 'error'; names: string[] } | null;
  activePreview: { status: 'ready' | 'error'; final: boolean } | null;
  pendingJob: PendingJob | 'unrecoverable' | null;
  investigatedPending: string | null;
  
  // Actions
  submitAnswer: (answer: string, defectPhotos: Photo[], finalPhotos: Photo[]) => Promise<void>;
  executeCommand: (cmd: WorkflowCommand['command'], justification?: string) => Promise<void>;
  submitReview: (decision: WorkflowReviewRequest['decision'], justification: string, photos: Photo[]) => Promise<void>;
  submitRepair: (decision: WorkflowRepairRequest['decision'], justification: string, photos: Photo[]) => Promise<void>;
  retryPendingJob: () => Promise<void>;
  recoverPendingJob: (mode: 'abandon' | 'investigate' | 'acknowledge') => Promise<void>;
  reload: () => Promise<void>;
}
```

#### Primary Rule Component Contract (`RuleExecutionCard`)
```typescript
export interface RuleExecutionCardProps {
  sectionTitle: string;
  ruleTitle: string;
  instructions?: string | null;
  ruleType: 'SAFETY_GATE' | 'INSPECTION_POINT' | 'APPROVED_ACTION';
  hazardousAnswer?: string | null;
  answer: string;
  onAnswerChange: (answer: string) => void;
  defectPhotos: Photo[];
  onDefectPhotosChange: (photos: Photo[]) => void;
  finalPhotos: Photo[];
  onFinalPhotosChange: (photos: Photo[]) => void;
  isFinalStep: boolean;
  previewLoading: boolean;
  previewError: boolean;
  onRetryPreview: () => void;
  onSubmit: () => void;
  disabled: boolean;
}
```

### Risks & Mitigations
- **Regression in Web Locks or Offline Recovery:** `WorkflowPage.test.tsx` heavily tests concurrent storage locks and recovery modes (`investigate`, `acknowledge`, `abandon`).
  - *Mitigation:* The `useWorkflowJob` hook retains the exact lock keys (`restricted-workflow-job-evidence:${id}`), session storage uncertainty markers, and error mappings without altering logical branching.
- **Identity-Switch Payload Stale Cache:** Switching users or organizations must invalidate the cached configuration payload.
  - *Mitigation:* The identity key `[user?.managedId, user?.organization?.managedId]` is retained inside `useWorkflowJob` with the exact ref-based cache store.
- **Visual Clutter on Tablets:**
  - *Mitigation:* Secondary evidence tables and repair logs are encapsulated in `EvidenceAccordion` (collapsed by default during normal rule answering).

# Testing

### Validation Approach
Verification of the refactored page design will rely on running the existing Vitest test suite and confirming that all behavioral contracts are strictly maintained. Because the design preserves existing DOM roles, button texts, and aria attributes, the refactoring should introduce zero breaking changes to existing tests.

### Key Scenarios
- **Rule Answering & Photo Submission:**
  - Safety Gate rendering with Yes/No radio controls and immediate escalation on hazardous answer.
  - Inspection Point rendering with No Defect Found / Defect Found and mandatory defect photo capture on FAIL.
  - Approved Action rendering with Issue Corrected / Issue Not Corrected.
  - Final step disposition preview triggering final photo capture.
- **Offline Locks & Error Recovery:**
  - `START_PENDING` and job evidence Web Locks (`navigator.locks.request`).
  - Storage event synchronization across tabs.
  - Recovering from uncertain network states via `investigate`, `acknowledge`, and `abandon`.
- **Role-Based Action Visibility:**
  - Operator view: Only basic commands (Go Back, Hold, Request Review) visible.
  - Technician/Supervisor view: Escalation review panel, repair panel, undo closed job, and terminate options enabled.
- **Configuration Payload Caching:**
  - Retrying configuration payload upon initial network failure.
  - Automatic cache clearing when identity (user ID or organization ID) changes.

### Edge Cases
- Invalid or non-integer job IDs in route (e.g. `/workflow-jobs/abc`) correctly displaying error alert.
- Unpinned or unsupported rule types displaying warning alert and disabling answering.
- Concurrency conflicts (HTTP 409) refreshing job state and recovering revision numbers cleanly.

### Test Changes
- **Existing Tests:** Preserve all 1,274 lines of tests in `WorkflowPage.test.tsx` without deleting or modifying any test assertions.
- **New Unit Tests:** Add focused component tests for:
  - `RuleExecutionCard.test.tsx`: Verifies radio button selections, label mappings, and photo slots.
  - `SafetyHandlingBanner.test.tsx`: Verifies alert colors and urgent technician list rendering.
  - `WorkflowHeader.test.tsx`: Verifies status badge colors and reload callback.

# Delivery Steps

### ✓ Step 1: Extract Job State, Web Locks, and Offline Persistence into useWorkflowJob Hook
Job lifecycle state, payload caching, offline pending uploads, and Web Locks concurrency are extracted from WorkflowPage.tsx into a dedicated, reusable custom hook.

- Create `app-frontend/src/pages/workflow/hooks/useWorkflowJob.ts` to manage active job state, configuration payload caching by user identity, answer preview calculation, and load synchronization.
- Move Web Locks handling (`restricted-workflow-job-evidence:${id}`), pending job staging, photo persistence in IndexedDB, and recovery actions (`abandon`, `investigate`, `acknowledge`) into the hook.
- Expose clear, typed actions (`submitAnswer`, `executeCommand`, `submitReview`, `submitRepair`, `retryPendingJob`, `recoverPendingJob`, `reload`) and state flags (`busy`, `blocked`, `error`, `pendingJob`).
- Ensure full backward compatibility with the existing 1,274 lines of tests in `WorkflowPage.test.tsx`.

### ✓ Step 2: Separate Device Intake into Dedicated WorkflowStartSection Component
Device type search, workflow availability verification, and intake photo staging are decoupled from active job execution.

- Create `app-frontend/src/pages/workflow/components/WorkflowStartSection.tsx` containing device search, device type selection, availability checking with retry, serial number input, and intake photo capture.
- Move the `START_PENDING` Web Lock and local storage staging logic into a focused sub-hook or helper (`useWorkflowStart.ts`).
- Update `WorkflowPage.tsx` to conditionally delegate to `WorkflowStartSection` when no route `jobId` is present, keeping the active execution path completely free of intake state and effects.

### ✓ Step 3: Implement Operator UI Presentation Components with Mantine Design Tokens
The unstyled raw HTML controls in WorkflowPage are replaced with Mantine design tokens, touch-friendly touch targets, and clear visual hierarchy.

- Create `WorkflowHeader.tsx` displaying Job ID, device metadata, lifecycle status badge, and reload button using Mantine `Card`, `Badge`, and `Group`.
- Create `SafetyHandlingBanner.tsx` for prominent high-contrast alerts (`Alert`, `ThemeIcon`) showing handling instructions, urgent safety escalations, and assigned technician names.
- Create `RuleExecutionCard.tsx` as the primary operator workbench card: section and rule titles (`Title`, `Text`), clear instructions, oversized touch-friendly segmented radio controls for Pass/Fail and Yes/No, inline photo captures, and a prominent submit button.
- Create `LifecycleActionBar.tsx` for secondary operator and supervisor commands (Go Back, Request Tech Review, Hold/Resume, Terminate, Undo) styled with Mantine `Button` variants and confirmation modals.
- Create `EvidenceAccordion.tsx` to house `EvidenceRequirements`, `EvidenceLinks`, and repair history in clean, collapsible Mantine `Accordion` panels to prevent visual clutter.
- Create `PendingUploadRecoveryBanner.tsx` for offline recovery and unrecoverable upload resolution.

### ✓ Step 4: Assemble Refactored WorkflowPage and Verify Test Suite
WorkflowPage.tsx is assembled as a clean orchestrator under 120 lines, fully verified against all unit and integration tests.

- Assemble all presentation components into `WorkflowPage.tsx` using Mantine `Container` and `Stack` in a focused single-column layout.
- Verify that all role-based visibility conditions (Operator vs. Technician/Supervisor) remain strictly enforced.
- Run the full test suite (`npmTest` via Vitest) ensuring all 1,274 lines of tests in `WorkflowPage.test.tsx`, `EvidenceLinks.test.tsx`, and `jobId.test.tsx` pass without regressions.