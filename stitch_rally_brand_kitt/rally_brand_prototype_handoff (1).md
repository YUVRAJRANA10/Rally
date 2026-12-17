# Rally — Build Club Brand & Prototype Handoff

## 1. Standalone Brand Assets (`brand/`)
All SVG assets use a transparent background and preserve the three-part **Collective “R”** mark:
- `rally-mark-color.svg` — Full-color Collective “R” mark (`32×32`)
- `rally-mark-mono-dark.svg` — One-color dark (`#1F1B12`) mark
- `rally-mark-mono-light.svg` — One-color light (`#FFF8F0`) mark
- `rally-wordmark-color.svg` — Horizontal Collective “R” + “Rally” wordmark (`132×32`)
- `rally-wordmark-mono-dark.svg` — One-color dark horizontal wordmark
- `rally-wordmark-mono-light.svg` — One-color light horizontal wordmark
- `rally-favicon-32.svg` — 32px favicon SVG
- `rally-favicon-16.svg` — Optically simplified 16px favicon SVG
- `tokens.json` — Exact color, font family, weight, and radius tokens

## 2. Design Tokens Summary

### Colors
- **Surfaces**: Page `#FFF8F0`, Card `#FFFFFF`, Inset `#F9F0E1`, Active Nav `#DCE5DD`
- **Ink**: Primary `#1F1B12`, Muted `#4B463C`, Subtle `#635E52`
- **Brand**: Evergreen `#00442D` (primary actions, white text), Coral `#FE694C` (use `#1F1B12` ink), Marigold `#FFB840` (use `#1F1B12` ink)
- **Borders & Focus**: Subtle `#EAE1D3`, Card `#CDC6B8`, Input `#7C766A`, Focus Ring `#1D5FA7`
- **Semantic**: Destructive `#B62419` / `#FFEDEA` / `#690001`, Success `#C0FFD7` / `#002111` / `#1B6B46`

### Typography
- **Display & Headings**: `Alegreya` — weights `600`, `700`, `800`
- **Body & UI Controls**: `PT Sans` — weights `400`, `700`
- **Compact Metadata Only**: `PT Mono` — weight `400`

## 3. Prototype Routes
- Public: `/`, `/discover`, `/rallies/:rallyId`
- Auth: `/signin`, `/signup`
- Signed-in Shell: `/my-rallies`, `/applications`, `/invitations`, `/notifications`, `/profile`
- Rally Management: `/rallies/new`, `/rallies/:rallyId/edit`, `/rallies/:rallyId/applications`
- Workspace: `/rallies/:rallyId/workspace`, `/rallies/:rallyId/workspace/tasks`, `/rallies/:rallyId/workspace/resources`, `/rallies/:rallyId/workspace/chat`

## 4. API / Product Dependency for Antigravity
- **Invitation Recipient Picker**: The current Rally API requires an `inviteeUserId` to send an invitation, but does not expose a user-search or builder-lookup endpoint. No builder-search flow has been invented in the UI. **Antigravity must resolve this API/product dependency** (either by adding a user-search endpoint or defining how an owner obtains/selects an invitee identifier) before designing or implementing the owner’s invitation-recipient picker.
