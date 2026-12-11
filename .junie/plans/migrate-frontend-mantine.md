---
sessionId: session-261111-161119-11fe
---

# Requirements

### Overview & Goals
The `app-frontend` originally used SASS (`.scss` stylesheets in `src/styles/` and component-level SCSS files) and a partial custom Mantine theme implementation. The goal of this migration is to:
1. Fully adopt **Mantine UI 7** and its built-in theming capabilities as the component library, design system foundation and **only** styling system.
2. Completely remove SASS (`sass` dependency and all `.scss` files) from the codebase.
3. Keep the Mantine theme (`src/theme/theme.ts`) as the single source of design tokens.

> **Revision note:** an earlier version of this plan also integrated **Tailwind CSS v4** for utility classes, with an `@theme` block mirroring the Mantine tokens. That integration was implemented and later removed (see Step 5): maintaining two token systems and two styling vocabularies side by side caused drift (hard-coded light colours that ignored dark mode, CSS-order conflicts between Tailwind's reset and Mantine). Styling now uses Mantine components, Mantine style props and CSS modules only.

### Scope
- **In Scope**:
  - Configuration of Mantine 7 theme (`src/theme/theme.ts`) with custom brand palettes (primary, secondary, tertiary, slate neutrals, semantic alert colors), typography, and component defaults.
  - Migration of all existing components (`Button`, `ConfirmModal`, `LanguageSwitcher`, `Header`, `AppLayout`, `Logo`) to Mantine components and style props.
  - Migration of page components (`LandingPage`, workflow pages) to Mantine layout structures.
  - Removal of all `.scss` files in `src/styles/` and component directories, uninstallation of `sass`, and removal of redundant PostCSS and Tailwind tooling.
  - Addition of task checklist tracking guidelines in `tasks.md`.
- **Out of Scope**:
  - Backend and API changes in `app-server` or Temporal workflows.
  - Addition of new business workflows or unrelated functional pages.
  - Switching routing or auth libraries (React Router v7 and Keycloak/OIDC remain as-is).

### User Stories
- **US-FE-1**: As a frontend developer, I want a single design token system in the Mantine theme so that component styling is consistent, type-safe, and rapid to develop, including dark mode.
- **US-FE-2**: As a UI developer, I want all legacy SASS files removed so that the build pipeline is leaner and styles are colocated with components via Mantine props and CSS modules.
- **US-FE-3**: As a maintainer, I want task tracking in `tasks.md` to clearly reflect the frontend migration steps linked to plan items.

### Functional Requirements
- **FR-1 (Mantine Theming)**: `src/theme/theme.ts` must define 10-shade color tuples for brand primary (`#467ff7`), secondary (`#f5c400`), tertiary (`#85cee4`), slate neutrals, and semantic colors (`danger`, `warning`). It must set the font family to `'Inter'` with system fallbacks, configure the default radius, and define component defaults.
- **FR-2 (Styling Approach)**: Components are styled with Mantine components and style props (`c`, `bg`, `fz`, `fw`, `mih`, responsive objects such as `w={{ base: '100%', sm: 'auto' }}`). Styling that props cannot express (hover effects, gradients, selector-based states) lives in colocated CSS modules (`*.module.css`) using Mantine CSS variables. Colours must use theme colours or scheme-aware Mantine variables (`--mantine-color-body`, `--mantine-color-default-hover`, `--mantine-color-<color>-light`, `c="bright"`, `c="<color>"`) so that dark mode works without extra rules. No utility-class framework is used.
- **FR-3 (Component Migration)**:
  - `AppLayout`: Replace custom wrapper and `AppLayout.scss` with Mantine `<Flex>` layout and a CSS module for scheme-aware page and header backgrounds.
  - `Header`: Replace `Header.scss` with Mantine `<Group>`, `<Title>`, `<Button component={NavLink}>`, `<Avatar>` and `<Menu>` / `<Menu.Item>`.
  - `Logo`: Replace `Logo.scss` with Mantine `<Image>` inside the router link.
  - `LanguageSwitcher`: Replace `LanguageSwitcher.scss` with Mantine `<SegmentedControl>` and flag icons with visually hidden language names.
  - `Button`: Replace custom SCSS button with a thin wrapper around Mantine `<Button>`.
  - `ConfirmModal`: Replace custom SCSS modal with Mantine `<Modal>` and Mantine `<Button>`s.
  - `LandingPage` and workflow pages: Migrate page layouts to Mantine `<Container>`, `<Title>`, `<Stack>`, `<Group>`, `<Paper>`, `<Alert>` and related components.
- **FR-4 (SASS Deprecation)**: All `.scss` files in `src/styles/` (`_variables.scss`, `_global.scss`, `_animations.scss`, `_fonts.scss`, `main.scss`) and component folders must be deleted. SASS compiler (`sass`) dependency must be removed from `package.json`.

### Non-Functional Requirements
- **Performance**: No CSS preprocessing step; the bundle contains Mantine's stylesheet plus small CSS modules.
- **Code Quality**: Passes `npm run build`, `npm run lint` (ESLint 10 with React hooks rules), and unit tests (`npm run test`).
- **Maintainability**: One styling vocabulary (Mantine) and one token source (the Mantine theme); light and dark mode handled through Mantine's colour scheme.

### Task Tracking Guidelines (`tasks.md`)
- Technical tasks for this migration must be tracked in `tasks.md`.
- Guidelines for working with the checklist:
  - Mark tasks as `[x]` upon completion and verify corresponding tests/checks pass.
  - Keep iteration phases intact; add new subtasks under the relevant iteration/section if needed.
  - Ensure every new or modified task is linked to a user story (`[US-FE-*]`) and development plan item (`[DP-*]`).
  - Maintain consistent Markdown formatting and indentation matching the existing `tasks.md` style.

# Technical Design

### Original Implementation
- **Styling Stack before the migration**:
  - SASS stylesheets located in `app-frontend/src/styles/`: `_variables.scss`, `_global.scss`, `_animations.scss`, `_fonts.scss`, and `main.scss`.
  - Component-specific `.scss` files: `Button.scss`, `ConfirmModal.scss`, `LanguageSwitcher.scss`, `AppLayout.scss`, `Header.scss`, `Logo.scss`, `Home.scss`.
  - Partial Mantine 7 setup in `src/theme/theme.ts` with placeholder colors (`customgreen`, `customPurple`) not aligned with the actual brand palette in `_variables.scss`.
  - Tailwind CSS 4 was listed in `devDependencies` (`tailwindcss`, `@tailwindcss/vite`, `@tailwindcss/postcss`), and Vite used `@tailwindcss/vite`.
  - `main.tsx` imported `@mantine/core/styles.css` and wrapped the app with `MantineProvider`.

### Key Decisions
1. **Mantine Theme as the Single Source of Truth for Design Tokens**:
   - *Decision*: Translate all brand colors, neutrals, semantic states, fonts and radii from `_variables.scss` into Mantine's `createTheme` configuration in `src/theme/theme.ts`.
   - *Rationale*: Mantine components natively read tokens from `MantineTheme`, ensuring automatic dark/light support, consistent focus states, and component variant styling.
2. **Mantine Style Props and CSS Modules instead of a Utility Framework** (revised):
   - *Decision*: Style with Mantine props; put the remainder in colocated CSS modules that use Mantine CSS variables. Tailwind CSS is not used.
   - *Rationale*: The earlier Tailwind integration required duplicating every token in an `@theme` block and invited hard-coded light-only colours (`bg-white`, `dark:` pairs) that diverged from Mantine's colour scheme. One vocabulary removes that drift.
3. **Mantine Primitives for Interactive Components**:
   - *Decision*: Replace custom modal, menu and switcher implementations (`ConfirmModal`, user menu, `LanguageSwitcher`) with Mantine `<Modal>`, `<Menu>` and `<SegmentedControl>`.
   - *Rationale*: Built-in accessibility (WAI-ARIA compliance, focus trapping, keyboard navigation) and transition animations without custom CSS/JS.
4. **Complete SASS Removal**:
   - *Decision*: Remove `sass` from `package.json`, delete all `.scss` files, and clean up `postcss.config.js`.
   - *Rationale*: Simplifies the build pipeline and prevents fragmented styling patterns.
5. **CSS Import Order**:
   - *Decision*: Import `@mantine/core/styles.css` first in `main.tsx`, before `App` and therefore before any component CSS module.
   - *Rationale*: CSS modules have the same specificity as Mantine's class rules, so they must come later in the cascade to override them (for example `UnstyledButton`'s border reset).

### Architecture Diagram
```mermaid
graph TD
    subgraph UI Entry & Providers
        Main[main.tsx] --> MantineCSS["@mantine/core/styles.css (imported first)"]
        Main --> MantineProvider[MantineProvider]
        MantineProvider --> MantineTheme[theme.ts - Mantine Theme Tokens]
        Main --> CustomCSS[custom.css - scrollbars, touch feedback]
    end

    subgraph Component Layer
        AppLayout[AppLayout.tsx - Mantine Flex + AppLayout.module.css]
        Header[Header.tsx - Mantine Group/Button/Menu]
        LangSwitch[LanguageSwitcher.tsx - Mantine SegmentedControl]
        Logo[Logo.tsx - Mantine Image]
        ConfirmModal[ConfirmModal.tsx - Mantine Modal]
        Button[Button.tsx - Mantine Button Wrapper]
        Pages[Pages: LandingPage, workflow pages + CSS modules]
    end

    AppLayout --> Header
    Header --> Logo
    Header --> LangSwitch
    Pages --> Button
    Pages --> ConfirmModal
    MantineTheme -.-> Component Layer
```

### Proposed Changes

#### 1. Theme Configuration (`src/theme/theme.ts`)
Map SASS variables to Mantine 10-shade color tuples (excerpt):
```typescript
import { createTheme, MantineColorsTuple } from '@mantine/core';

export const brand: MantineColorsTuple = [
  '#eef4ff',
  '#dbe7fe',
  '#b9d1fd',
  '#85b3fc',
  '#5b93fa',
  '#467ff7', // primary base ($primary-color)
  '#2a64ea',
  '#1d4ecc',
  '#183ea5',
  '#183584',
];

export const theme = createTheme({
  primaryColor: 'brand',
  fontFamily: "'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif",
  colors: { brand, secondary, tertiary, slate, danger, warning },
  defaultRadius: 'md',
  cursorType: 'pointer',
});
```
`index.html` loads only the Inter font from Google Fonts.

#### 2. Component Refactorings
- **`src/components/layout/AppLayout.tsx`**: Mantine `<Flex direction="column" mih="100vh">` with a `<main>` flex child; `AppLayout.module.css` provides scheme-aware page and header backgrounds.
- **`src/components/layout/header/Header.tsx`**: Sticky `<Box component="header">` with `<Group>`, navigation links as `<Button component={NavLink}>`, and a `<Menu>` user dropdown.
- **`src/components/button/Button.tsx`**: Delegate to Mantine `<Button>` with theme colours mapped from the wrapper's variants.
- **`src/components/confirmModal/ConfirmModal.tsx`**: Mantine `<Modal opened={open} onClose={onCancel} title={title}>` with Mantine buttons.
- **`src/components/languageSwitcher/LanguageSwitcher.tsx`**: Mantine `<SegmentedControl>` with flag icons and visually hidden language names.
- **`src/pages/landing/*` and `src/pages/workflow/*`**: Mantine `<Container>`, `<Stack>`, `<Title>`, `<Text>`, `<Paper>`, `<Alert>`, `<Table>`; hover, frosted and gradient effects in `landing.module.css`, answer tiles in `RuleExecutionCard.module.css`.

### File Structure Changes
```
app-frontend/
├── src/
│   ├── components/
│   │   ├── button/
│   │   │   ├── Button.tsx               [MODIFIED: Mantine Button wrapper]
│   │   │   └── Button.scss              [DELETED]
│   │   ├── confirmModal/
│   │   │   ├── ConfirmModal.tsx         [MODIFIED: uses Mantine Modal]
│   │   │   └── ConfirmModal.scss        [DELETED]
│   │   ├── languageSwitcher/
│   │   │   ├── LanguageSwitcher.tsx     [MODIFIED: uses Mantine SegmentedControl]
│   │   │   └── LanguageSwitcher.scss    [DELETED]
│   │   ├── layout/
│   │   │   ├── header/
│   │   │   │   ├── Header.tsx           [MODIFIED: uses Mantine]
│   │   │   │   └── Header.scss          [DELETED]
│   │   │   ├── AppLayout.tsx            [MODIFIED: uses Mantine]
│   │   │   ├── AppLayout.module.css     [CREATED: scheme-aware backgrounds]
│   │   │   └── AppLayout.scss           [DELETED]
│   │   └── logo/
│   │       ├── Logo.tsx                 [MODIFIED: uses Mantine Image]
│   │       └── Logo.scss                [DELETED]
│   ├── pages/
│   │   ├── home/
│   │   │   └── Home.scss                [DELETED]
│   │   └── landing/
│   │       ├── LandingPage.tsx          [MODIFIED: styled with Mantine]
│   │       └── landing.module.css       [CREATED: hover/frosted/gradient effects]
│   ├── styles/                          [DELETED directory]
│   │   ├── _animations.scss             [DELETED]
│   │   ├── _fonts.scss                  [DELETED]
│   │   ├── _global.scss                 [DELETED]
│   │   ├── _variables.scss              [DELETED]
│   │   └── main.scss                    [DELETED]
│   ├── theme/
│   │   └── theme.ts                     [MODIFIED: brand palette & Mantine theme]
│   ├── index.css                        [DELETED: Tailwind import & @theme removed]
│   └── main.tsx                         [MODIFIED: Mantine styles imported first]
├── package.json                         [MODIFIED: remove sass, postcss-cli, tailwindcss, @tailwindcss/vite, postcss]
└── vite.config.ts                       [MODIFIED: Tailwind plugin removed]
```

### Risks & Mitigations
- **CSS Order between Mantine and CSS Modules**:
  - *Risk*: Component CSS modules lose against Mantine's own class rules when Mantine's stylesheet loads later (equal specificity).
  - *Mitigation*: Import `@mantine/core/styles.css` as the first import in `main.tsx`.
- **Dark Mode Regressions**:
  - *Risk*: Hard-coded colours (`white`, fixed hex backgrounds) stay light in dark mode.
  - *Mitigation*: Use theme colours and scheme-aware Mantine variables; in CSS modules, scope dark-only rules with `:where([data-mantine-color-scheme='dark']) &`.
- **Breaking Component API**:
  - *Risk*: Modifying component props (e.g. in `Button` or `ConfirmModal`) breaks call sites across pages.
  - *Mitigation*: Retain backward-compatible component prop signatures (e.g. `open`, `onConfirm`, `onCancel`) while delegating internals to Mantine.

# Testing

### Validation Approach
Verification is performed via build tool execution, static analysis, and automated test execution within `app-frontend`:
1. **Build Verification**: Execute `npm run build` (`tsc -b && vite build`) to ensure TypeScript compiles without type errors and Vite bundles without missing stylesheet references.
2. **Lint Verification**: Execute `npm run lint` (`eslint .`) to ensure all React components, hooks, and Mantine usages adhere to linting standards.
3. **Unit & Component Testing**: Execute `npm run test` (`vitest run`) to verify rendered component behavior and modal interactions. Components that render Mantine components are wrapped in `MantineProvider` in tests.
4. **Visual Check**: Render the main screens in light and dark mode, because jsdom does not apply real CSS.

### Key Scenarios
- **Theme & Color Rendering**:
  - Verify that `<MantineProvider theme={theme}>` supplies the `brand` and `secondary` colors to buttons, badges, and active navigation links.
  - Verify that page, header and cards switch colours together in dark mode.
- **Navigation & Layout Flow**:
  - Verify `AppLayout` renders `Header` and the active page outlet without layout shift or broken scrolling.
  - Verify `Header` responsive behavior on desktop and mobile breakpoints, and `aria-current="page"` on the active link.
- **Language Switcher Interaction**:
  - Verify selecting a language option in `LanguageSwitcher` checks it and changes language via `react-i18next`.
- **Modal Dialog Lifecycle**:
  - Verify `ConfirmModal` opens when triggered, renders confirmation title and message, and properly invokes `onConfirm` and `onCancel` callbacks.

### Edge Cases
- **Modal Focus Trap & ESC Key**: Ensure Mantine `<Modal>` traps focus and closes cleanly when pressing the Escape key or clicking outside.
- **Missing SASS Imports**: Ensure zero dangling `.scss` imports remain across all `.tsx` and `.ts` files after deleting the `styles` directory.
- **Accessible Names**: Buttons whose text Mantine wraps in inner spans are queried by role and name in tests, not by text.

### Test Changes
- Update or create component unit tests using `@testing-library/react` and `vitest` in `app-frontend/src/components/`:
  - `Button.test.tsx`: Test button rendering, variant styles, click handlers, and disabled states.
  - `ConfirmModal.test.tsx`: Test modal open/close transitions and callback invocations.
  - `LanguageSwitcher.test.tsx`: Test that each language option renders as a radio and that selecting it switches language.
  - `Header.test.tsx`: Test sign-in without a user, the active navigation link, and logging out via the user menu.

# Delivery Steps

### ✓ Step 1: Setup Mantine Theming
Mantine 7 theming is configured, providing a design system that replaces custom SASS variables.

- Configure Mantine 7 `theme.ts` using `createTheme()` with custom brand color palettes (10-shade tuples for primary, secondary, tertiary, slate and semantic colours), typography, radii, and Mantine component defaults.
- Update `src/main.tsx` to verify `MantineProvider` wrapping and import `@mantine/core/styles.css` before the application components.
- *(Originally also set up Tailwind CSS v4 with an `@theme` token mirror; reverted in Step 5.)*

### ✓ Step 2: Migrate Layout and Navigation Components
Application shell, navigation bar, logo, and language switcher are rewritten using Mantine components.

- Migrate `AppLayout.tsx` to a Mantine flex layout and remove `AppLayout.scss`.
- Rewrite `Header.tsx` using Mantine `<Group>`, `<Button component={NavLink}>`, `<Avatar>` and `<Menu>`, removing `Header.scss`.
- Update `Logo.tsx` to Mantine `<Image>`, removing `Logo.scss`.
- Refactor `LanguageSwitcher.tsx` to Mantine `<SegmentedControl>`, replacing `LanguageSwitcher.scss`.

### ✓ Step 3: Migrate UI Elements and Page Views
Common UI controls and page views are migrated to Mantine primitives.

- Refactor `Button.tsx` into a thin wrapper around Mantine `<Button>`, removing `Button.scss`.
- Migrate `ConfirmModal.tsx` to Mantine `<Modal>` with `<Group>`, `<Text>`, and `<Button>` subcomponents, removing `ConfirmModal.scss`.
- Refactor `LandingPage.tsx` and the workflow pages to Mantine layout containers (`<Container>`, `<Title>`, `<Stack>`, `<Grid>`, `<Paper>`), removing `Home.scss`.
- Verify responsive behavior and interactive states across all migrated components.

### ✓ Step 4: Deprecate SASS, Clean Up Build, and Update Task Tracking
All SASS dependencies, styling files, and legacy configurations are eliminated, and task tracking documentation is updated.

- Remove `src/styles/` SCSS files (`_variables.scss`, `_global.scss`, `_animations.scss`, `_fonts.scss`, `main.scss`) and uninstall `sass` / obsolete `postcss-cli` from `package.json`.
- Clean up `postcss.config.js` and ensure `npm run build`, `npm run lint`, and `npm run test` pass with zero SASS references.
- Update `tasks.md` with checklist tasks for the frontend migration following project conventions (marking `[x]` upon completion, preserving phases, linking to user stories).

### ✓ Step 5: Remove Tailwind CSS
Tailwind CSS is removed so that Mantine is the only styling system and token source.

- Replace remaining raw HTML elements and Tailwind utility classes with Mantine components, style props and CSS modules (`landing.module.css`, `AppLayout.module.css`, `RuleExecutionCard.module.css`).
- Replace `dark:` class pairs with scheme-aware Mantine colours and variables; make page and header backgrounds follow the colour scheme.
- Delete `src/index.css` (Tailwind import and `@theme`), remove the `@tailwindcss/vite` plugin from `vite.config.ts`, and uninstall `tailwindcss`, `@tailwindcss/vite` and `postcss`.
- Remove unused legacy CSS, fonts and images; standardise on the Inter font; make the initial loading screen follow the colour scheme.
- Verify with `npm run build`, `npm run lint`, `npm run test` and light/dark screenshots of the main screens.
