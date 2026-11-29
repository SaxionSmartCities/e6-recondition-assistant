---
sessionId: session-261111-173712-gv81
---

# Requirements

### Overview & Goals
The **Reconditioning Assistant** is a guided work system that enables operators, technicians, and supervisors to safely, consistently, and traceably recondition household electrical and electronic devices.

The objective of this design is to create a modern, role-adaptive, and highly maintainable **Landing Page** built with **Mantine UI 7** and **Tailwind CSS**. The landing page serves as the daily operational command center for three primary user personas:
1. **Operators (Non-Technical)**: Need low cognitive load, rapid barcode intake/scanning, one-click access to resume active guided workflows, and clear station progress tracking.
2. **Technicians (Specialists)**: Need direct access to escalated jobs requiring physical diagnostics, component repair, replacement part logging, and technical re-testing.
3. **Supervisors (Shift Leads & Quality Managers)**: Need real-time visibility into shop floor metrics (active jobs, hard stops, throughput, yield), an urgent escalation review queue with mandatory override justifications, and shortcuts to configuration governance.

---

### Scope
- **In Scope**:
  - Role-adaptive dashboard layout with customizable perspective switching (Operator / Technician / Supervisor views).
  - Unauthenticated visitor landing hero with OIDC authentication CTA and system overview.
  - Operational KPI stat cards (Active Jobs, Completed Today, Escalations Awaiting Review, First-Pass Quality Yield).
  - Role-tailored Action Hub (Scan/Intake Device, Resume In-Progress Workflow, Technical Diagnostics Queue, Supervisor Review, Configuration Management).
  - Quick Intake Modal with barcode input and UNU-key category selector.
  - Tabbed Work Queues (My Station Jobs, Escalation & Hard-Stop Queue, Recent Activity / Audit Stream).
  - Supervisor Escalation Quick-Review Drawer/Modal with mandatory justification logging.
  - Full internationalization support (`en` and `nl` via `react-i18next`).
  - Dark/Light mode theme harmony with existing Mantine theme and responsive desktop/touch-kiosk optimization.

- **Out of Scope**:
  - Step-by-step guided workflow wizard execution screens (handled by dedicated workflow runner routes).
  - Full configuration editor / layered configuration JSON tree editor (handled by `/configurations` route).
  - Direct hardware USB barcode scanner drivers (uses standard keyboard-wedge barcode input or camera scan).

---

### User Stories

#### Operator User Stories
- **US-LP-1 (Quick Intake)**: *As an Operator*, I want to scan or enter a device barcode directly from the landing page, *so that* I can start a new guided reconditioning workflow without navigating through nested menus.
- **US-LP-2 (One-Click Resume)**: *As an Operator*, I want to see my current in-progress job highlighted with a single "Resume Workflow" button, *so that* I can immediately continue where I left off after a break or station handover.
- **US-LP-3 (Station Progress)**: *As an Operator*, I want to see simple metrics showing how many devices I processed today and how many passed inspection, *so that* I can track my daily output without information overload.

#### Technician User Stories
- **US-LP-4 (Technical Queue)**: *As a Technician*, I want a filtered queue showing devices that failed functional/safety tests or require component repairs, *so that* I can prioritize complex electrical diagnostics and part replacements.
- **US-LP-5 (Diagnostic Context)**: *As a Technician*, I want each queue item to display the failure reason and UNU category, *so that* I can prepare the appropriate tools and replacement components before starting repair.

#### Supervisor User Stories
- **US-LP-6 (Escalation & Hard-Stop Review)**: *As a Supervisor*, I want an urgent queue of safety hard-stops and escalated jobs requiring approval, *so that* I can inspect defect evidence and unlock or scrap devices with recorded justification.
- **US-LP-7 (Shop Floor KPI Dashboard)**: *As a Supervisor*, I want live operational indicators (Active Jobs, Throughput, Failure Rate, Escalation Backlog), *so that* I can balance shop workloads and identify bottlenecks.
- **US-LP-8 (Perspective Switching)**: *As a Supervisor*, I want the ability to switch my view between Supervisor, Technician, and Operator perspectives, *so that* I can assist team members at their stations without logging out.

---

### Functional Requirements
- **FR-1: Role-Based Content Rendering**: The page must automatically detect the user's role (`Operator`, `Technician`, `Supervisor`) from `useAuth()` and emphasize the appropriate action cards and queues by default.
- **FR-2: Station Header & Status**: Display user greeting, organization/facility name, active shift/station identifier, current role badge, and role switcher for multi-role users.
- **FR-3: Quick Intake Barcode Flow**: An intake input trigger opening a modal with device barcode auto-focus, UNU category selector with search, and direct dispatch to `POST /api/v1/jobs`.
- **FR-4: Live KPI Metric Grid**: Display 4 key metrics with trend indicators, color-coded badges, and icon badges.
- **FR-5: Interactive Tabbed Queue System**:
  - Filterable by status (`In Progress`, `Escalated`, `Awaiting Tech Review`, `Completed`).
  - Searchable by Job ID, Device Category, or Serial Number.
  - Action buttons per row (`Resume`, `Diagnose`, `Review Escalation`, `View Audit Log`).
- **FR-6: Supervisor Escalation Quick Modal**: Modal displaying intake photo, triggered safety/functional rule failure, operator comments, and mandatory resolution action (Unlock / Route to Tech / Scrap) with justification text area.
- **FR-7: Responsive & Accessible Layout**: Touch-friendly button sizes (min 44px height), high color contrast adhering to WCAG 2.1 AA, keyboard navigable, and full responsiveness across tablet/desktop kiosks.

# Technical Design

### Current Implementation
- `app-frontend/src/pages/landing/LandingPage.tsx` is currently a placeholder container with basic title text.
- `app-frontend/src/App.tsx` routes `/` to `<LandingPage />` wrapped inside `<AppLayout />` and `<AuthProvider />`.
- `app-frontend/src/components/layout/header/Header.tsx` provides logo, navigation links, language switcher (`LanguageSwitcher`), and Keycloak user menu.
- `app-frontend/src/theme/theme.ts` defines Mantine custom color palettes (`brand`, `secondary`, `tertiary`, `slate`, `danger`, `warning`) and default styling.
- `app-frontend/src/models/user.ts` and `useAuth.ts` expose the authenticated `User` object with `hasRole(role)` and `organization` data.

---

### Key Decisions
1. **Unified Adaptive Landing Page vs. Separate Route Dashboards**:
   - *Decision*: Build a single, highly cohesive landing page with modular role-specific sections and an interactive perspective toggle rather than separate URL routes (`/operator`, `/supervisor`).
   - *Rationale*: Supervisors frequently step in as operators or technicians; operators may hold dual roles. A single URL (`/`) simplifies bookmarking, station kiosk deployment, and session restoration.
2. **Component Decomposition & Maintainability**:
   - *Decision*: Break the landing page into distinct, single-responsibility custom components under `src/pages/landing/components/` instead of a monolithic file.
   - *Rationale*: Keeps components under 150 lines, facilitates isolated unit testing with Vitest, and makes maintenance straightforward.
3. **Mantine 7 + Tailwind CSS Synergy**:
   - *Decision*: Utilize Mantine 7 core primitives (`SimpleGrid`, `Paper`, `Badge`, `Tabs`, `Modal`, `Button`, `ThemeIcon`, `SegmentedControl`, `RingProgress`) for layout, accessibility, and stateful widgets, paired with Tailwind utility classes for fine-tuned spacing, responsive flexbox, and gradients.
4. **Mockable Service Layer**:
   - *Decision*: Introduce `src/services/landing.service.ts` with typed async methods and fallback mock data for offline development and testing before backend REST endpoints are fully bound.

---

### Architecture Diagram

```mermaid
graph TD
    User([User / Station Kiosk]) --> AuthContext[AuthContext / Keycloak]
    AuthContext --> LandingPage[LandingPage.tsx]
    
    subgraph "Landing Page View Decomposition"
        LandingPage --> AuthCheck{Is Authenticated?}
        AuthCheck -->|No| LandingHero[LandingHero: Welcome & OIDC Login]
        AuthCheck -->|Yes| AuthenticatedDashboard[Authenticated Dashboard]
        
        AuthenticatedDashboard --> StationHeader[StationHeader & RolePerspectiveSelector]
        AuthenticatedDashboard --> KpiStatsGrid[KpiStatsGrid: Live Operational Metrics]
        AuthenticatedDashboard --> QuickActionGrid[QuickActionGrid: Role-Tailored Action Cards]
        AuthenticatedDashboard --> JobQueueSection[JobQueueSection: Tabbed Work Queues]
    end

    subgraph "Interactive Modals & Workflows"
        QuickActionGrid -->|Intake Click| QuickIntakeModal[QuickIntakeModal: Barcode & UNU Category]
        JobQueueSection -->|Review Click| EscalationModal[EscalationQuickActionModal: Override & Justification]
        QuickIntakeModal -->|Start Job| WorkflowRoute[/workflow/:jobId / Workflow Wizard]
        JobQueueSection -->|Resume Job| WorkflowRoute
    end

    subgraph "Data & Services Layer"
        AuthenticatedDashboard -.-> LandingService[landing.service.ts / API Client]
        LandingService -.-> RESTApi[app-server REST API: /api/v1/jobs]
    end
```

---

### Components Breakdown

| Component | Responsibility | Mantine Elements Used |
| :--- | :--- | :--- |
| `LandingHero.tsx` | Unauthenticated visitor hero introducing the Reconditioning Assistant with Login CTA | `Container`, `Title`, `Text`, `Button`, `Group`, `ThemeIcon`, `SimpleGrid`, `Paper` |
| `StationHeader.tsx` | Displays user name, facility location, current station, role badges, and perspective switcher | `Group`, `Avatar`, `Badge`, `Text`, `Title`, `Select` / `SegmentedControl` |
| `RolePerspectiveSelector.tsx` | Pill toggle allowing supervisors/technicians to view operator or technician views | `SegmentedControl`, `Group`, `Badge` |
| `KpiStatsGrid.tsx` | 4 responsive cards showing Active Jobs, Completed Today, Escalations Pending, First-Pass Yield | `SimpleGrid`, `Paper`, `Group`, `Text`, `ThemeIcon`, `Badge`, `Progress` |
| `QuickActionGrid.tsx` | Primary action cards (Scan Intake, Resume Active Job, Tech Queue, Supervisor Overrides) | `SimpleGrid`, `Card`, `ThemeIcon`, `Button`, `Text`, `Title`, `Badge` |
| `JobQueueSection.tsx` | Tabbed lists for Active Station Jobs, Escalation & Hard Stops, and Recent Completed | `Tabs`, `Table`, `Badge`, `ActionIcon`, `TextInput`, `Pagination`, `Group` |
| `QuickIntakeModal.tsx` | Dialog to scan/type Device Barcode, pick UNU category, and initiate workflow | `Modal`, `TextInput`, `Select`, `Button`, `Group`, `Stack`, `Alert` |
| `EscalationQuickActionModal.tsx` | Supervisor override modal with failure summary and mandatory justification input | `Modal`, `Textarea`, `Radio.Group`, `Button`, `Image`, `Badge`, `Stack` |

---

### File Structure

```
app-frontend/src/
├── models/
│   ├── user.ts                         # Existing user domain model
│   └── landing.ts                      # NEW: Queue items, KPI stats, UNU categories, role filters
├── services/
│   ├── api.service.ts                  # Existing Axios instance
│   └── landing.service.ts              # NEW: Landing page data fetching & mock fallbacks
├── pages/
│   └── landing/
│       ├── LandingPage.tsx             # REFACTORED: Main landing page coordinator
│       └── components/
│           ├── LandingHero.tsx         # NEW: Unauthenticated visitor hero
│           ├── StationHeader.tsx       # NEW: Greeting, location & role badge
│           ├── RolePerspectiveSelector.tsx # NEW: Perspective toggle
│           ├── KpiStatsGrid.tsx        # NEW: Operational metrics grid
│           ├── QuickActionGrid.tsx     # NEW: Role-tailored action cards
│           ├── JobQueueSection.tsx     # NEW: Tabbed work queues & table
│           ├── QuickIntakeModal.tsx    # NEW: Barcode intake dialog
│           └── EscalationQuickActionModal.tsx # NEW: Supervisor override dialog
public/locales/
├── en/translation.json                 # UPDATED: Reconditioning landing page i18n keys
└── nl/translation.json                 # UPDATED: Dutch translations for landing page
```

---

### Data Models / Contracts

```typescript
// src/models/landing.ts

export type UserRoleType = 'OPERATOR' | 'TECHNICIAN' | 'SUPERVISOR' | 'ADMIN';

export type JobStatusType = 
  | 'INTAKE' 
  | 'IN_PROGRESS' 
  | 'SAFETY_GATE' 
  | 'ESCALATED' 
  | 'TECH_REVIEW' 
  | 'COMPLETED' 
  | 'SCRAPPED';

export interface UNUCategoryOption {
  code: string;       // e.g. "0204"
  name: string;       // e.g. "Vacuum Cleaners"
  group: string;      // e.g. "Small Household Appliances"
  riskLevel: 'LOW' | 'MEDIUM' | 'HIGH';
}

export interface JobQueueItem {
  jobId: string;
  deviceId: string;
  unuCategory: string;
  unuCategoryName: string;
  currentSection: string;       // e.g. "visual-inspection", "functional-test"
  status: JobStatusType;
  assignedOperator: string;
  startedAt: string;
  lastUpdated: string;
  escalationReason?: string;
  thumbnailUrl?: string;
}

export interface ShopKpiStats {
  activeJobsCount: number;
  completedTodayCount: number;
  escalationsPendingCount: number;
  firstPassYieldPercentage: number;
  averageCycleTimeMinutes: number;
}

export interface EscalationResolutionRequest {
  jobId: string;
  decision: 'UNLOCK_RESUME' | 'ROUTE_TECHNICIAN' | 'SCRAP_RECYCLE';
  justification: string;
  supervisorId: string;
}
```

---

### UX & Maintainability Standards
- **Component Modularity**: Every child component is exported as an independent unit, accepting well-typed props and callback handlers.
- **Mantine 7 Styling**: Consistent use of semantic theme colors (`c="brand.6"`, `bg="brand.0"`, `color="danger"`), ensuring dark-mode and theme responsiveness.
- **Defensive Data Handling**: Loading skeletons (`Skeleton`) and empty state illustrations when queues are empty.
- **Accessibility**: ARIA labels on icon buttons, keyboard navigable modal traps, high contrast badge colors.

# Testing

### Validation Approach
Verification of the Landing Page design and implementation will be performed through automated unit/component tests in Vitest and React Testing Library, visual verification of all role perspectives, and responsive viewport checks.

---

### Key Scenarios

1. **Unauthenticated Visitor Experience**:
   - Access landing page without active Keycloak session.
   - Verify `LandingHero` is displayed with application purpose and "Log In via IAM" button.
   - Verify no private queues or station data are leaked.

2. **Operator Daily Workflow**:
   - Log in as user with `Operator` role.
   - Verify `StationHeader` displays operator greeting and current facility.
   - Verify "Quick Intake" and "Resume Active Job" are prominent in `QuickActionGrid`.
   - Click "Scan / Intake Device" -> enter barcode and select UNU category -> submit -> verify modal triggers job creation callback.
   - Verify "My Station Jobs" tab lists active items with "Resume" buttons.

3. **Technician Escalated Repair Flow**:
   - Log in as user with `Technician` role (or switch perspective to Technician).
   - Verify "Technical Repair Queue" card displays count of escalated devices.
   - Verify job queue displays failure reasons (e.g., "Motor Test Failure - Excessive Vibration").
   - Click "Diagnose" -> verify navigation/action trigger to technician workbench.

4. **Supervisor Operational Oversight & Escalation Override**:
   - Log in as user with `Supervisor` role.
   - Verify `KpiStatsGrid` displays accurate shop counts.
   - Click "Review & Resolve" on an escalated item in the Escalations queue.
   - In `EscalationQuickActionModal`, verify validation prevents submitting without justification text.
   - Submit justification -> verify resolution callback and queue item status update.

5. **Multi-Role Perspective Switching**:
   - Log in as a user with multiple roles (e.g., `Supervisor` and `Operator`).
   - Switch perspective using `RolePerspectiveSelector`.
   - Verify active tabs, default quick actions, and queue focus dynamically update to match the selected perspective.

6. **Internationalization (`en` / `nl`)**:
   - Switch language using `LanguageSwitcher` in the header.
   - Verify all landing page headers, badges, table columns, metrics, and modal dialogs translate accurately.

---

### Edge Cases
- **Empty Queues**: Display friendly Mantine `EmptyState` / informational banner when no jobs or escalations are pending.
- **Network / API Failures**: Display Mantine `Alert` with retry button if KPI stats or queue data fail to load.
- **Extremely Long Device IDs / Text**: Ellipsis and tooltip handling in queue tables to prevent layout overflow.
- **Touch / Mobile Kiosk Viewports**: Multi-column grids (`SimpleGrid`) gracefully collapse to 1 or 2 columns on small screens.

---

### Test Changes
- `src/pages/landing/LandingPage.test.tsx`: Integration test verifying role-based rendering and unauthenticated hero display.
- `src/pages/landing/components/StationHeader.test.tsx`: Unit tests for greeting, role badges, and perspective switcher.
- `src/pages/landing/components/KpiStatsGrid.test.tsx`: Unit tests verifying formatted KPI values and progress bars.
- `src/pages/landing/components/QuickIntakeModal.test.tsx`: Form validation and submission test.
- `src/pages/landing/components/EscalationQuickActionModal.test.tsx`: Mandatory justification validation test.

# Delivery Steps

### ✓ Step 1: Define Landing Page Data Contracts, Mock Services, and Localization
Set up foundational data contracts, TypeScript types, mock services, and internationalization strings for landing page queues, KPIs, and job status.

- Create TypeScript models and interfaces in `src/models/landing.ts` (`JobQueueItem`, `EscalationQueueItem`, `ShopKpiStats`, `RolePerspective`).
- Add REST client / mock service in `src/services/landing.service.ts` to fetch operator active jobs, supervisor escalation queue, and KPI metrics.
- Update `public/locales/en/translation.json` and `public/locales/nl/translation.json` with localized strings for role titles, metrics, action buttons, table columns, and status badges.
- Add unit tests for `landing.service.ts` and data parsing functions.

### ✓ Step 2: Implement Header, Role Perspective Selector, and KPI Statistics Grid
Build reusable Mantine UI components for user greeting, station info, role perspective switcher, and operational KPI metric cards.

- Implement `StationHeader.tsx` displaying logged-in user name, assigned location/station, active role badge, and role switcher for multi-role users.
- Implement `RolePerspectiveSelector.tsx` using Mantine `SegmentedControl` to switch between Operator, Technician, and Supervisor views.
- Implement `KpiStatsGrid.tsx` with Mantine `SimpleGrid`, `Paper`, `Badge`, and `ThemeIcon` displaying Active Jobs, Completed Today, Escalations Pending, and First-Pass Quality Yield.
- Implement `LandingHero.tsx` for unauthenticated visitors highlighting the purpose of the Guided Reconditioning Assistant with a Keycloak login trigger.
- Add unit tests for `StationHeader` and `KpiStatsGrid` verifying rendering across roles.

### ✓ Step 3: Implement Role-Tailored Action Hub and Quick Intake Modal
Implement role-specific quick action cards and the interactive device intake / barcode scanner modal.

- Implement `QuickActionGrid.tsx` rendering role-tailored action cards (Intake / Resume for Operator; Technical Queue / Diagnostics for Technician; Escalation Review / Shop Floor Analytics for Supervisor).
- Implement `QuickIntakeModal.tsx` using Mantine `Modal`, `TextInput` for Barcode/Device ID, UNU-key category `Select`, and initial condition preview.
- Integrate Mantine notifications / toast alerts for successful intake job initiation and navigation to the guided workflow screen.
- Add component tests for `QuickActionGrid` and `QuickIntakeModal` input validation.

### ✓ Step 4: Implement Role Work Queues and Escalation Resolution Modal
Build interactive queue tables with tabs for active station jobs, escalated hard stops, and completed jobs, plus the supervisor review dialog.

- Implement `JobQueueSection.tsx` using Mantine `Tabs`, `Table`, `Badge`, `ActionIcon`, and `Pagination` supporting search filtering and status badges.
- Implement `ActiveJobsTable.tsx` for Operator and Technician showing Job ID, UNU Category, current step (e.g., `visual-inspection`), elapsed time, and one-click 'Resume' action.
- Implement `EscalationsTable.tsx` for Supervisors and Technicians showing hard-stop trigger reasons, operator notes, and 'Review & Resolve' action.
- Implement `EscalationQuickActionModal.tsx` allowing supervisors to review defect details and submit unlock/scrap decisions with mandatory justification text.
- Add component and interaction tests for queue filtering, tab switching, and escalation modal validation.

### ✓ Step 5: Assemble Landing Page, Connect Routing, and Verify Quality Checks
Assemble the complete landing page in `LandingPage.tsx`, wire with authentication context, and verify responsive design and test coverage.

- Refactor `src/pages/landing/LandingPage.tsx` to assemble `LandingHero`, `StationHeader`, `QuickActionGrid`, `KpiStatsGrid`, and `JobQueueSection` dynamically based on authentication and active role.
- Connect landing page actions to React Router navigation (`/workflow/:jobId`, `/configurations`, `/reports`).
- Verify responsive layout across desktop, tablet, and touch-screen kiosks in the repair shop.
- Run complete test suite and code quality checks (`npm test`, `npm run lint`, `npm run build`).