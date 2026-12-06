---
name: Kinetic Obsidian
colors:
  surface: '#10141a'
  surface-dim: '#10141a'
  surface-bright: '#353940'
  surface-container-lowest: '#0a0e14'
  surface-container-low: '#181c22'
  surface-container: '#1c2026'
  surface-container-high: '#262a31'
  surface-container-highest: '#31353c'
  on-surface: '#dfe2eb'
  on-surface-variant: '#c7c4d7'
  inverse-surface: '#dfe2eb'
  inverse-on-surface: '#2d3137'
  outline: '#908fa0'
  outline-variant: '#464554'
  surface-tint: '#c0c1ff'
  primary: '#c0c1ff'
  on-primary: '#1000a9'
  primary-container: '#8083ff'
  on-primary-container: '#0d0096'
  inverse-primary: '#494bd6'
  secondary: '#4edea3'
  on-secondary: '#003824'
  secondary-container: '#00a572'
  on-secondary-container: '#00311f'
  tertiary: '#ffb95f'
  on-tertiary: '#472a00'
  tertiary-container: '#ca8100'
  on-tertiary-container: '#3e2400'
  error: '#ffb4ab'
  on-error: '#690005'
  error-container: '#93000a'
  on-error-container: '#ffdad6'
  primary-fixed: '#e1e0ff'
  primary-fixed-dim: '#c0c1ff'
  on-primary-fixed: '#07006c'
  on-primary-fixed-variant: '#2f2ebe'
  secondary-fixed: '#6ffbbe'
  secondary-fixed-dim: '#4edea3'
  on-secondary-fixed: '#002113'
  on-secondary-fixed-variant: '#005236'
  tertiary-fixed: '#ffddb8'
  tertiary-fixed-dim: '#ffb95f'
  on-tertiary-fixed: '#2a1700'
  on-tertiary-fixed-variant: '#653e00'
  background: '#10141a'
  on-background: '#dfe2eb'
  surface-variant: '#31353c'
typography:
  headline-xl:
    fontFamily: Plus Jakarta Sans
    fontSize: 32px
    fontWeight: '700'
    lineHeight: 40px
    letterSpacing: -0.025em
  headline-xl-mobile:
    fontFamily: Plus Jakarta Sans
    fontSize: 26px
    fontWeight: '700'
    lineHeight: 34px
    letterSpacing: -0.02em
  headline-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 24px
    fontWeight: '600'
    lineHeight: 32px
    letterSpacing: -0.02em
  headline-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 18px
    fontWeight: '600'
    lineHeight: 26px
    letterSpacing: -0.015em
  headline-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 15px
    fontWeight: '600'
    lineHeight: 22px
    letterSpacing: -0.01em
  body-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 15px
    fontWeight: '400'
    lineHeight: 24px
    letterSpacing: -0.005em
  body-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 13px
    fontWeight: '400'
    lineHeight: 20px
    letterSpacing: 0em
  body-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 18px
    letterSpacing: 0em
  label-md:
    fontFamily: JetBrains Mono
    fontSize: 12px
    fontWeight: '500'
    lineHeight: 16px
    letterSpacing: -0.01em
  label-sm:
    fontFamily: JetBrains Mono
    fontSize: 11px
    fontWeight: '500'
    lineHeight: 14px
    letterSpacing: 0.02em
  code-inline:
    fontFamily: JetBrains Mono
    fontSize: 12px
    fontWeight: '400'
    lineHeight: 16px
    letterSpacing: 0em
rounded:
  sm: 0.25rem
  DEFAULT: 0.5rem
  md: 0.75rem
  lg: 1rem
  xl: 1.5rem
  full: 9999px
spacing:
  gutter: 1rem
  gutter-desktop: 1.5rem
  margin: 1rem
  margin-desktop: 2rem
  space-xs: 0.25rem
  space-sm: 0.5rem
  space-md: 0.75rem
  space-lg: 1.25rem
  space-xl: 2rem
---

## Brand & Style

This design system embodies high-leverage technical collaboration. The visual character rejects generic SaaS templates and garish cyber-tropes, instead championing precision tooling, tactical density, and structural clarity reminiscent of high-end developer workspaces. 

### Brand Personality & Core Values
- **Engineered Velocity:** Every element projects low-latency execution and high responsiveness. Micro-interactions are snappy (100–180ms), layouts prioritize scan-speed, and navigational patterns mirror keyboard-first command interfaces.
- **Craft & Rigor:** UI surfaces avoid ornamental fluff. Visual rhythm is disciplined through strict alignment, crisp 1px borders, and nuanced tonal contrast.
- **Pragmatic Density:** Built for builders. Complex team rosters, tech stacks, open roles, and repository activities are presented with compact economy without visual clutter.

### Design Movement & Aesthetic Form
The system utilizes a **Technical Modernist / Refined Linear-Dark** approach:
- Deep graphite and obsidian canvas layers establishing spatial hierarchy through value rather than heavy drop shadows.
- Micro-hairline borders (`rgba(255, 255, 255, 0.08)` to `0.12`) defining layout boundaries with architectural precision.
- Laser-focused typographic pairing of an ultra-clean geometric sans-serif for UI structure alongside a disciplined monospace for stack tags, commits, role counts, and metadata.
- Selective, functional chromatic accents: Electric Indigo serves as the energetic brand spine, tempered by crisp semantic signals (Emerald for recruiting status, Amber for countdowns and urgent alerts).

## Colors

The palette is engineered exclusively for dark-first, low eye-strain environments. It deliberately replaces stark pure black (`#000000`) with layered graphite and slate values to retain depth, micro-contrast, and spatial layering.

### Surface System
- **Canvas Base (`#0D1117`):** The foundational substrate behind all layout sections and navigation sidebars.
- **Surface Level 1 (`#13171F`):** Standard container background for content panels, data tables, and major structural panes.
- **Surface Level 2 (`#161B22`):** Interactive items, list items, card bodies, and standard input backdrops.
- **Surface Level 3 (`#1C2128`):** Hover states, nested code blocks, active pill filters, and elevated popovers or modal headers.

### Chromatic Accents
- **Primary (Electric Indigo - `#6366F1`):** Primary interactions, focused input rings, active workspace indicators, and critical workflow triggers. Supported by Indigo Deep (`#4F46E5`) for pressed states and Indigo Light (`#818CF8`) for subtle icon fills or active text highlights.
- **Secondary (Emerald - `#10B981`):** Strictly reserved for 'Open Role', 'Recruiting', verified teammate status, and positive repository synchronization indicators.
- **Tertiary (Amber - `#F59E0B`):** Reserved for deadline countdowns, hackathon timers, under-review applications, and pending requests.
- **Neutral Foregrounds:** High-contrast text at `#F3F4F6` (96% luminance), secondary descriptive text at `#9CA3AF`, and subtle tertiary/disabled metadata at `#6B7280`.

## Typography

The typography system pairs **Plus Jakarta Sans** with **JetBrains Mono** to bridge human product readability and developer-first data fidelity.

### Usage Guidance
- **Plus Jakarta Sans:** Primary voice for all structural interface headings, modal titles, profile summaries, and general body copy. Its crisp geometry maintains absolute clarity at condensed sizes (12–14px), preventing eye fatigue in data-dense matrices.
- **JetBrains Mono:** Reserved for stack badges (`React`, `Rust`, `Kubernetes`), numerical counters (e.g., `3/5 Members`), countdown timers, short IDs, commit hashes, and keyboard shortcut glyphs (`⌘K`, `Shift + N`).
- **Pacing & Optical Balance:** Negative letter-spacing is applied progressively as headline scale increases to produce an authoritative, cohesive visual line. Monospace tokens maintain standard or slightly relaxed tracking for instant character discrimination.

## Layout & Spacing

The layout model enforces a high-density, fluid 12-column grid optimized for real-time dashboards, split-pane team workspaces, and roster columns.

### Layout Mechanics
- **Grid Architecture:** 12-column fluid grid system across desktop viewports. Common container widths scale up to a maximum constrained canvas of 1440px for wide displays, while toolbars and persistent activity rails span the full viewport width.
- **Column Spans:** Project and team cards strictly consume 4 columns (3 across on 1440px screens) or 6 columns (2 across on medium laptops). Split project views utilize a 4-column meta/sidebar panel paired with an 8-column primary workspace canvas.
- **Responsive Adaptations:**
  - **Desktop (1024px+):** Full 12-column structure with 1.5rem gutters, persistent left command bar (narrow 64px or expanded 240px), and fluid work panes.
  - **Tablet (768px – 1023px):** 8-column layout with 1rem gutters and 1.25rem margins; sidebars collapse into slide-over sheets or an icon-only dock.
  - **Mobile (< 768px):** 4-column layout with 1rem margins and 0.75rem gutters. Dual-pane boards reflow sequentially into swipeable tabs or stacked cards.

## Elevation & Depth

Visual plane differentiation is established primarily through **tonal tiering and 1px hairline boundary definitions** rather than heavy blurred drop shadows. This preserves a lean, tactile desktop-app feel.

### Surface Elevation Levels
- **Level 0 (Base Substrate):** `#0D1117` with no borders. Houses global canvas backdrops, sidebars, and inactive track regions.
- **Level 1 (Card & Content Panes):** `#13171F` encapsulated by a 1px uniform border of `rgba(255, 255, 255, 0.08)`. No drop shadow.
- **Level 2 (Hovered Panels & Elevated Modules):** `#161B22` featuring a refined border of `rgba(255, 255, 255, 0.12)` and a muted ambient shadow: `box-shadow: 0 4px 20px -2px rgba(0, 0, 0, 0.5)`.
- **Level 3 (Overlays, Modals, Command Menus):** `#1C2128` enclosed by `rgba(255, 255, 255, 0.15)` with an ambient shadow: `box-shadow: 0 16px 40px -8px rgba(0, 0, 0, 0.7), 0 0 0 1px rgba(99, 102, 241, 0.1)`. Modals deploy a backdrop blur of `backdrop-filter: blur(8px)` with `background-color: rgba(13, 17, 23, 0.75)`.

### Border Discipline
All card borders, dividers, and separators utilize precise 1px stroke lines. Gradients across borders are prohibited except for deliberate, localized interactive focus states where a subtle linear sweep of `linear-gradient(to right, rgba(99,102,241,0.4), rgba(16,185,129,0.2))` may signal an active recruiting priority.

## Shapes

The design system enforces a calibrated balance between modern curvature and compact developer tool density.

### Shape Hierarchy
- **Base Geometry (`roundedness: 2` = 0.5rem / 8px):** Standard containers, project cards, dialog containers, form fields, and dropdown menus. 
- **Compact Units (`rounded-sm` = 0.25rem / 4px):** Code blocks, tag badges, status dots, small icon-only utility buttons, and monospace chip metadata.
- **Large Panels (`rounded-lg` = 1rem / 16px):** Primary viewport-centering modal dialogs and workspace canvas wrappers.
- **Pill Exception (`rounded-full`):** Explicitly restricted to active presence indicators, avatar cutouts, and interactive filter pills (e.g., role filtering toggles).

## Components

### Buttons
- **Primary:** Solid `#6366F1` background, `#FFFFFF` text, font weight 600. Subtle top-edge inset highlight (`box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.2)`). Hover transitions to `#4F46E5`.
- **Secondary / Ghost:** Background `rgba(255, 255, 255, 0.04)`, 1px border `rgba(255, 255, 255, 0.1)`, text `#F3F4F6`. Hover triggers background `rgba(255, 255, 255, 0.08)` and border `rgba(255, 255, 255, 0.16)`.
- **Destructive / Alert:** Background `rgba(239, 68, 68, 0.1)`, border `rgba(239, 68, 68, 0.2)`, text `#EF4444`.
- **Sizing:** Compact (28px height, 11px font for tables and code contexts), Regular (34px height, 13px font for standard actions), Large (42px height, 14px font for key workflow CTAs).

### Chips & Tech Badges
- **Stack Tags (JetBrains Mono):** 22px height, 4px roundedness. Background `#161B22`, border 1px `rgba(255, 255, 255, 0.08)`, text `#9CA3AF`. Hover highlights text to `#F3F4F6`.
- **Status Chips:**
  - *Open / Recruiting:* Background `rgba(16, 185, 129, 0.1)`, text `#10B981`, 1px border `rgba(16, 185, 129, 0.2)`. Accompanied by a 6px pulsing green indicator dot.
  - *Under Review / Countdown:* Background `rgba(245, 158, 11, 0.1)`, text `#F59E0B`, 1px border `rgba(245, 158, 11, 0.2)`.

### Cards & Project Panes
- Background `#13171F`, 8px roundedness, 1px border `rgba(255, 255, 255, 0.08)`. Padding strictly locked at `1rem` (16px) or `1.25rem` (20px). No superfluous card headers or giant illustrations; structured with title, tech stack badge cluster, member avatar stack, and status right-aligned. Hover shifts border to `rgba(99, 102, 241, 0.3)`.

### Input Fields & Search Bars
- Background `#161B22`, border 1px `rgba(255, 255, 255, 0.1)`. Height 36px, font size 13px, text `#F3F4F6`, placeholder `#6B7280`.
- Focus state: Border shifts to `#6366F1`, backed by a 2px outer glow (`box-shadow: 0 0 0 2px rgba(99, 102, 241, 0.25)`).
- Search input includes a right-aligned command shortcut badge (`⌘K`) in 10px JetBrains Mono.

### Checkboxes & Radios
- Size: 16x16px, background `#161B22`, border 1px `rgba(255, 255, 255, 0.2)`, roundedness 4px (checkbox) or 50% (radio).
- Checked state: Background `#6366F1`, border `#6366F1`, displaying a crisp white micro-checkmark icon.

### Lists & Activity Feeds
- Compact row height (40–44px per item). Separated by 1px divider lines (`rgba(255, 255, 255, 0.04)`). Interactive rows have zero border-radius changes, using background fade to `#161B22` on hover.

### Specialized Component: Command Palette (`⌘K`)
- Center-fixed overlay, width 580px, background `#1C2128`, border `rgba(255, 255, 255, 0.14)`, shadow `0 24px 64px rgba(0, 0, 0, 0.8)`. Features direct search, teammate jumping, project switching, and quick status changes.