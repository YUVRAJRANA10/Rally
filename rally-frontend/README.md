# Rally Frontend

React + Vite + TypeScript client for Rally, styled with the Craft-Slate design system and backed by the Spring Boot API in `../rally-backend`.

## Prerequisites

- **Node.js** 20+ (tested on Node `v24.11.1` with npm `11.6.2`)
- **Rally backend** running locally at `http://localhost:8080` (with PostgreSQL 18)

## Environment Setup

Copy `.env.example` to `.env` if your backend runs on a URL other than `http://localhost:8080`:

```powershell
Copy-Item .env.example .env
```

The frontend reads `VITE_API_BASE_URL` (defaults to `http://localhost:8080`). Keep Vite running on port `5173` (`strictPort: true` in `vite.config.ts`) so credentialed requests (`HttpOnly` cookies + `X-XSRF-TOKEN` CSRF protection) match the backend's exact allowed CORS origins.

## Commands

Run all commands inside `rally-frontend/`:

```powershell
# 1. Install pinned dependencies
npm install

# 2. Start the local development server (http://localhost:5173)
npm run dev

# 3. Type-check and create a production build in dist/
npm run build

# 4. Preview the production build locally
npm run preview
```

## Project Structure

- `public/brand/` — Extracted transparent Rally SVG marks, wordmarks, favicons, and `tokens.json`.
- `src/api/` — HTTP client (`client.ts`), DTO contracts (`types.ts`), and typed REST functions (`endpoints.ts`).
- `src/auth/` — Auth session context (`AuthContext.tsx`) and post-login return intent helpers.
- `src/components/` — Reusable UI primitives (brand lockup, status/skill chips, alerts, mobile navigation drawer, route guards).
- `src/layouts/` — Distinct navigation shells (`PublicLayout`, `AuthLayout`, `AppLayout`, `WorkspaceLayout`).
- `src/pages/` — Feature pages for Landing, Discover, Rally Detail, Sign In/Sign Up, My Rallies, Create/Edit Rally, My Applications, and upcoming slice placeholders.
- `src/styles/` — CSS custom properties (`tokens.css`) and Craft-Slate layout/control styles (`global.css`).
