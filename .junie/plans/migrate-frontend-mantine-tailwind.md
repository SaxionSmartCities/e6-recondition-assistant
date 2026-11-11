---
sessionId: session-261111-161119-11fe
---

# Requirements

### Overview & Goals
The `app-frontend` currently uses SASS (`.scss` stylesheets in `src/styles/` and component-level SCSS files) and a partial custom Mantine theme implementation. The goal of this migration is to:
1. Fully adopt **Mantine UI 7** and its built-in theming capabilities as the primary component library and design system foundation.
2. Integrate **Tailwind CSS v4** for utility-first styling and layout composition.
3. Completely remove SASS (`sass` dependency and all `.scss` files) from the codebase.
4. Establish clear design token parity between Mantine's theme and Tailwind CSS v4 variables.

### Scope
- **In Scope**:
  - Configuration of Mantine 7 theme (`src/theme/theme.ts`) with custom brand palettes (primary, secondary, slate neutrals, semantic alert colors), typography scales, and component default overrides.
  - Setup of Tailwind CSS v4 (`@tailwindcss/vite` and `src/index.css`) with `@theme` token definitions mirroring the Mantine design tokens.
  - Migration of all existing components (`Button`, `ConfirmModal`, `LanguageSwitcher`, `Header`, `AppLayout`, `Logo`) to Mantine components and Tailwind CSS utility classes.
  - Migration of page components (`Home`, `LandingPage`) to Mantine layout structures and Tailwind classes.
  - Removal of all `.scss` files in `src/styles/` and component directories, and uninstallation of `sass` and redundant PostCSS tooling.
  - Addition of task checklist tracking guidelines in `tasks.md`.
- **Out of Scope**:
  - Backend and API changes in `app-server` or Temporal workflows.
  - Addition of new business workflows or unrelated functional pages.
  - Switching routing or auth libraries (React Router v7 and Keycloak/OIDC remain as-is).

### User Stories
- **US-FE-1**: As a frontend developer, I want a unified design token system shared between Mantine UI and Tailwind CSS so that component styling is consistent, type-safe, and rapid to develop.
- **US-FE-2**: As a UI developer, I want all legacy SASS files removed so that the build pipeline is leaner and styles are colocated with components via Mantine props and Tailwind utility classes.
- **US-FE-3**: As a maintainer, I want task tracking in `tasks.md` to clearly reflect the frontend migration steps linked to plan items.

### Functional Requirements
- **FR-1 (Mantine Theming)**: `src/theme/theme.ts` must define 10-shade color tuples for brand primary (`#467ff7`), secondary (`#f5c400`), tertiary (`#85cee4`), slate neutrals, and semantic colors. It must set primary font family to `'Poppins', 'Inter', sans-serif`, configure custom radii, and define component default styles.
- **FR-2 (Tailwind CSS v4 Integration)**: Tailwind CSS v4 must be loaded via `@import "tailwindcss";` in `src/index.css`. Theme tokens (colors, font, breakpoints) must be defined in `@theme` to ensure interoperability with Mantine tokens without style clashes.
- **FR-3 (Component Migration)**:
  - `AppLayout`: Replace custom wrapper and `AppLayout.scss` with Mantine `<AppShell>` or semantic flex/grid layout using Tailwind classes.
  - `Header`: Replace `Header.scss` with Mantine `<Container>`, `<Group>`, `<Menu>`, and Tailwind utility classes.
  - `Logo`: Replace `Logo.scss` with Tailwind typography and SVG styling.
  - `LanguageSwitcher`: Replace `LanguageSwitcher.scss` with Mantine `<Menu>` / `<Select>` and Tailwind classes.
  - `Button`: Replace custom SCSS button with Mantine `<Button>` or a styled wrapper.
  - `ConfirmModal`: Replace custom SCSS modal with Mantine `<Modal>`.
  - `Home` / `LandingPage`: Migrate page layouts to Mantine `<Container>`, `<Title>`, `<Stack>`, `<Grid>` and Tailwind utility classes.
- **FR-4 (SASS Deprecation)**: All `.scss` files in `src/styles/` (`_variables.scss`, `_global.scss`, `_animations.scss`, `_fonts.scss`, `main.scss`) and component folders must be deleted. SASS compiler (`sass`) dependency must be removed from `package.json`.

### Non-Functional Requirements
- **Performance**: Zero-runtime CSS generation from Tailwind v4; bundle size reduced by eliminating SASS runtime overhead.
- **Code Quality**: Passes `npm run build`, `npm run lint` (ESLint 10 with React hooks rules), and unit tests (`npm run test`).
- **Maintainability**: Clear separation of concerns between Mantine component semantics and Tailwind utility layout classes.

### Task Tracking Guidelines (`tasks.md`)
- Technical tasks for this migration must be tracked in `tasks.md`.
- Guidelines for working with the checklist:
  - Mark tasks as `[x]` upon completion and verify corresponding tests/checks pass.
  - Keep iteration phases intact; add new subtasks under the relevant iteration/section if needed.
  - Ensure every new or modified task is linked to a user story (`[US-FE-*]`) and development plan item (`[DP-*]`).
  - Maintain consistent Markdown formatting and indentation matching the existing `tasks.md` style.

# Technical Design

### Current Implementation
- **Current Styling Stack**:
  - SASS stylesheets located in `app-frontend/src/styles/`: `_variables.scss`, `_global.scss`, `_animations.scss`, `_fonts.scss`, and `main.scss`.
  - Component-specific `.scss` files: `Button.scss`, `ConfirmModal.scss`, `LanguageSwitcher.scss`, `AppLayout.scss`, `Header.scss`, `Logo.scss`, `Home.scss`.
  - Partial Mantine 7 setup in `src/theme/theme.ts` with placeholder colors (`customgreen`, `customPurple`) not aligned with the actual brand palette in `_variables.scss`.
  - Tailwind CSS 4 is already listed in `devDependencies` (`tailwindcss`, `@tailwindcss/vite`, `@tailwindcss/postcss`), and Vite uses `@tailwindcss/vite`.
  - `main.tsx` imports `@mantine/core/styles.css` and wraps the app with `MantineProvider`.

### Key Decisions
1. **Mantine Theme as the Single Source of Truth for Design Tokens**:
   - *Decision*: Translate all brand colors, neutrals, semantic states, fonts, radii, and breakpoints from `_variables.scss` into Mantine's `createTheme` configuration in `src/theme/theme.ts`.
   - *Rationale*: Mantine components natively read tokens from `MantineTheme`, ensuring automatic dark/light support, consistent focus states, and component variant styling.
2. **Tailwind CSS v4 `@theme` Synchronisation**:
   - *Decision*: Declare shared color aliases, fonts, and breakpoints in `src/index.css` under `@theme` matching Mantine tokens.
   - *Rationale*: Allows developers to use Tailwind utilities (`bg-brand-500`, `text-slate-600`, `font-sans`) while maintaining 100% visual parity with Mantine components (`<Button color="brand">`).
3. **Mantine Primitives for Interactive Components**:
   - *Decision*: Replace custom modal and menu implementations (`ConfirmModal`, `LanguageSwitcher`) with Mantine `<Modal>` and `<Menu>`.
   - *Rationale*: Built-in accessibility (WAI-ARIA compliance, focus trapping, keyboard navigation) and transition animations without custom CSS/JS.
4. **Complete SASS Removal**:
   - *Decision*: Remove `sass` from `package.json`, delete all `.scss` files, and clean up `postcss.config.js`.
   - *Rationale*: Simplifies build pipeline, improves build times with Vite + Tailwind 4, and prevents fragmented styling patterns.

### Architecture Diagram
```mermaid
graph TD
    subgraph UI Entry & Providers
        Main[main.tsx] --> MantineProvider[MantineProvider]
        MantineProvider --> MantineTheme[theme.ts - Mantine Theme Tokens]
        Main --> GlobalCSS[index.css - Tailwind v4 @import & @theme]
    end

    subgraph Component Layer
        AppLayout[AppLayout.tsx - AppShell]
        Header[Header.tsx - Mantine Group/Menu + Tailwind]
        LangSwitch[LanguageSwitcher.tsx - Mantine Menu]
        Logo[Logo.tsx - Tailwind SVG / Typography]
        ConfirmModal[ConfirmModal.tsx - Mantine Modal]
        Button[Button.tsx - Mantine Button Wrapper]
        Pages[Pages: Home.tsx, LandingPage.tsx]
    end

    AppLayout --> Header
    Header --> Logo
    Header --> LangSwitch
    Pages --> Button
    Pages --> ConfirmModal
    MantineTheme -.-> Component Layer
    GlobalCSS -.-> Component Layer
```

### Proposed Changes

#### 1. Theme Configuration (`src/theme/theme.ts`)
Map SASS variables to Mantine 10-shade color tuples:
```typescript
import { createTheme, MantineColorsTuple } from '@mantine/core';

const brand: MantineColorsTuple = [
  '#eef4ff',
  '#dbe7fe',
  '#b9d1fd',
  '#85b3fc',
  '#467ff7', // primary base ($primary-color)
  '#2a64ea',
  '#1d4ecc',
  '#183ea5',
  '#183584',
  '#182d6e',
];

const secondary: MantineColorsTuple = [
  '#fffde7',
  '#fff9c4',
  '#fff59d',
  '#fff176',
  '#ffee58',
  '#f5c400', // secondary base ($secondary-color)
  '#f57f17',
  '#e65100',
  '#bf360c',
  '#8d2500',
];

export const theme = createTheme({
  primaryColor: 'brand',
  fontFamily: "'Poppins', 'Inter', -apple-system, BlinkMacSystemFont, sans-serif",
  colors: {
    brand,
    secondary,
  },
  defaultRadius: 'md',
  cursorType: 'pointer',
});
```

#### 2. Tailwind CSS Configuration (`src/index.css`)
```css
@import "tailwindcss";

@theme {
  --color-brand-50: #eef4ff;
  --color-brand-100: #dbe7fe;
  --color-brand-500: #467ff7;
  --color-brand-600: #2a64ea;

  --color-secondary-500: #f5c400;

  --color-slate-50: #f8fafc;
  --color-slate-100: #f1f5f9;
  --color-slate-200: #e2e8f0;
  --color-slate-600: #475569;
  --color-slate-900: #0f172a;

  --font-sans: 'Poppins', 'Inter', sans-serif;
  --radius-card: 18px;
}
```

#### 3. Component Refactorings
- **`src/components/layout/AppLayout.tsx`**: Replace custom `.page` CSS with `<AppShell>` or `<div className="min-h-screen bg-slate-50 flex flex-col">`.
- **`src/components/layout/header/Header.tsx`**: Use Mantine `<header className="h-16 border-b border-slate-200 bg-white">` with `<Container>`, `<Group>`, and `<Menu>` for user dropdown.
- **`src/components/button/Button.tsx`**: Delegate to Mantine `<Button>` with configured `color="brand"` or variants (`filled`, `light`, `outline`).
- **`src/components/confirmModal/ConfirmModal.tsx`**: Utilize Mantine `<Modal opened={isOpen} onClose={onCancel} title={title}>`.
- **`src/components/languageSwitcher/LanguageSwitcher.tsx`**: Use Mantine `<Menu>` or `<Select>` styled with Tailwind flex utilities and flag icons.
- **`src/pages/home/Home.tsx` & `LandingPage.tsx`**: Use Mantine `<Container size="lg">`, `<Stack>`, `<Title order={2}>`, `<Text c="dimmed">`, and Tailwind grid utilities.

### File Structure Changes
```
app-frontend/
├── src/
│   ├── components/
│   │   ├── button/
│   │   │   ├── Button.tsx               [MODIFIED: uses Mantine/Tailwind]
│   │   │   └── Button.scss              [DELETED]
│   │   ├── confirmModal/
│   │   │   ├── ConfirmModal.tsx         [MODIFIED: uses Mantine Modal]
│   │   │   └── ConfirmModal.scss        [DELETED]
│   │   ├── languageSwitcher/
│   │   │   ├── LanguageSwitcher.tsx     [MODIFIED: uses Mantine Menu/Select]
│   │   │   └── LanguageSwitcher.scss    [DELETED]
│   │   ├── layout/
│   │   │   ├── header/
│   │   │   │   ├── Header.tsx           [MODIFIED: uses Mantine + Tailwind]
│   │   │   │   └── Header.scss          [DELETED]
│   │   │   ├── AppLayout.tsx            [MODIFIED: uses Mantine + Tailwind]
│   │   │   └── AppLayout.scss           [DELETED]
│   │   └── logo/
│   │       ├── Logo.tsx                 [MODIFIED: uses Tailwind]
│   │       └── Logo.scss                [DELETED]
│   ├── pages/
│   │   ├── home/
│   │   │   ├── Home.tsx                 [MODIFIED: uses Mantine + Tailwind]
│   │   │   └── Home.scss                [DELETED]
│   │   └── landing/
│   │       └── LandingPage.tsx          [MODIFIED: styled with Mantine/Tailwind]
│   ├── styles/                          [DELETED directory]
│   │   ├── _animations.scss             [DELETED]
│   │   ├── _fonts.scss                  [DELETED]
│   │   ├── _global.scss                 [DELETED]
│   │   ├── _variables.scss              [DELETED]
│   │   └── main.scss                    [DELETED]
│   ├── theme/
│   │   └── theme.ts                     [MODIFIED: brand palette & Mantine theme]
│   ├── index.css                        [CREATED/MODIFIED: Tailwind v4 import & @theme]
│   └── main.tsx                         [MODIFIED: updated css imports]
├── package.json                         [MODIFIED: remove sass, postcss-cli]
└── vite.config.ts                       [MODIFIED: verify Tailwind v4 plugin]
```

### Risks & Mitigations
- **CSS Preflight & Mantine Specificity Conflict**:
  - *Risk*: Tailwind's preflight resets might alter default styles of Mantine components (e.g. input borders or button alignments).
  - *Mitigation*: Ensure `@mantine/core/styles.css` is imported before/after appropriate Tailwind layers and verify component visual appearance.
- **Color Token Divergence**:
  - *Risk*: Discrepancy between Tailwind class colors (e.g. `bg-brand-500`) and Mantine props (e.g. `color="brand"`).
  - *Mitigation*: Define the exact hexadecimal palette values in `theme.ts` tuples and reference identical hex codes in `index.css` `@theme`.
- **Breaking Component API**:
  - *Risk*: Modifying component props (e.g. in `Button` or `ConfirmModal`) breaks call sites across pages.
  - *Mitigation*: Retain backward-compatible component prop signatures (e.g. `isOpen`, `onConfirm`, `onCancel`) while delegating internals to Mantine.

# Testing

### Validation Approach
Verification is performed via build tool execution, static analysis, and automated test execution within `app-frontend`:
1. **Build Verification**: Execute `npm run build` (`tsc -b && vite build`) to ensure TypeScript compiles without type errors and Vite bundles without missing stylesheet references.
2. **Lint Verification**: Execute `npm run lint` (`eslint .`) to ensure all React components, hooks, and Mantine usages adhere to linting standards.
3. **Unit & Component Testing**: Execute `npm run test` (`vitest run`) to verify rendered component behavior and modal interactions.

### Key Scenarios
- **Theme & Color Rendering**:
  - Verify that `<MantineProvider theme={theme}>` supplies the `brand` and `secondary` colors to buttons, badges, and active navigation links.
  - Verify Tailwind utilities (e.g., `text-brand-500`, `bg-slate-50`) render matching color values.
- **Navigation & Layout Flow**:
  - Verify `AppLayout` renders `Header` and the active page outlet without layout shift or broken scrolling.
  - Verify `Header` responsive behavior on desktop and mobile breakpoints.
- **Language Switcher Interaction**:
  - Verify clicking `LanguageSwitcher` opens the Mantine dropdown menu and changes language via `react-i18next`.
- **Modal Dialog Lifecycle**:
  - Verify `ConfirmModal` opens when triggered, renders confirmation title and message, and properly invokes `onConfirm` and `onCancel` callbacks.

### Edge Cases
- **Modal Focus Trap & ESC Key**: Ensure Mantine `<Modal>` traps focus and closes cleanly when pressing the Escape key or clicking outside.
- **Missing SASS Imports**: Ensure zero dangling `.scss` imports remain across all `.tsx` and `.ts` files after deleting the `styles` directory.
- **Tailwind v4 Layer Ordering**: Ensure `@import "tailwindcss";` and `@mantine/core/styles.css` do not cause unwanted style overrides on inputs or buttons.

### Test Changes
- Update or create component unit tests using `@testing-library/react` and `vitest` in `app-frontend/src/components/`:
  - `Button.test.tsx`: Test button rendering, variant styles, click handlers, and disabled states.
  - `ConfirmModal.test.tsx`: Test modal open/close transitions and callback invocations.
  - `LanguageSwitcher.test.tsx`: Test language selection menu item rendering and selection triggers.

# Delivery Steps

### ✓ Step 1: Setup Mantine Theming and Tailwind CSS 4 Design Tokens
Mantine 7 theming and Tailwind CSS 4 design tokens are configured, providing a unified design system that replaces custom SASS variables.

- Configure Mantine 7 `theme.ts` using `createTheme()` with custom brand color palettes (10-shade tuples for primary, secondary, and tertiary), typography scale ('Poppins', 'Inter'), radii, and Mantine component defaults.
- Set up `src/index.css` with Tailwind CSS v4 `@import "tailwindcss";` and `@theme` directives defining shared color tokens, fonts, and breakpoints to match Mantine tokens.
- Update `src/main.tsx` to verify `MantineProvider` wrapping and ensure proper CSS cascading/layer order between Mantine styles (`@mantine/core/styles.css`) and Tailwind CSS utilities.
- Clean up `vite.config.ts` to ensure `@tailwindcss/vite` is properly integrated without conflicting PostCSS configurations.

### ✓ Step 2: Migrate Layout and Navigation Components
Application shell, navigation bar, logo, and language switcher are rewritten using Mantine layout components and Tailwind CSS utilities.

- Migrate `AppLayout.tsx` to Mantine `<AppShell>` (or semantic container with Tailwind layout classes) and remove `AppLayout.scss`.
- Rewrite `Header.tsx` using Mantine `<Group>`, `<Container>`, `<Menu>`, and Tailwind utility classes for responsive navigation styling, removing `Header.scss`.
- Update `Logo.tsx` with Tailwind utility classes and Mantine color tokens, removing `Logo.scss`.
- Refactor `LanguageSwitcher.tsx` to use Mantine `<Menu>` / `<Select>` with Tailwind classes, replacing `LanguageSwitcher.scss`.

### ✓ Step 3: Migrate UI Elements and Page Views
Common UI controls and page views are migrated to Mantine primitives and Tailwind CSS styling.

- Refactor `Button.tsx` to leverage Mantine `<Button>` with configured theme variants or replace with a thin wrapper using Mantine/Tailwind styling, removing `Button.scss`.
- Migrate `ConfirmModal.tsx` to Mantine `<Modal>` component with `<Group>`, `<Text>`, and `<Button>` subcomponents, removing `ConfirmModal.scss`.
- Refactor `Home.tsx` and `LandingPage.tsx` views to use Mantine layout containers (`<Container>`, `<Title>`, `<Stack>`, `<Grid>`) and Tailwind classes, removing `Home.scss`.
- Verify responsive behavior and interactive states across all migrated components.

### ✓ Step 4: Deprecate SASS, Clean Up Build, and Update Task Tracking
All SASS dependencies, styling files, and legacy configurations are eliminated, and task tracking documentation is updated.

- Remove `src/styles/` SCSS files (`_variables.scss`, `_global.scss`, `_animations.scss`, `_fonts.scss`, `main.scss`) and uninstall `sass` / obsolete `postcss-cli` from `package.json`.
- Clean up `postcss.config.js` and ensure `npm run build`, `npm run lint`, and `npm run test` pass with zero SASS references.
- Update `tasks.md` with checklist tasks for the frontend migration following project conventions (marking `[x]` upon completion, preserving phases, linking to user stories).