# Rally — Development Progress

**Last updated:** 2026-12-07
**Current phase:** Phase 2 — Rally Management and Discovery
**Overall status:** In Progress

---

## Current Task

Implement Phase 2: `rallies`, `open_roles`, `role_skills`, and `memberships` migrations (`V5`, `V6`), core `membership` domain/authorization (`RallyAuthorizationService`), and `rally` CRUD, lifecycle transitions, and discovery APIs.

---

## Completed Phases

### Phase 0 — Foundation ✅
**Completed:** 2026-11-23 (verified end-to-end 2026-12-07)
**Verified:**
- Spring Boot `3.4.2` / Java `17` backend scaffold in `rally-backend/`
- Stateless `SecurityConfig`, `WebConfig` CORS, `GlobalExceptionHandler` (`ErrorResponse`), `JwtService` (`HS256`, Base64 secret, `prod` fail-fast on missing `JWT_SECRET`)
- `GET /actuator/health` → `200 {"status":"UP"}` against local PostgreSQL 18.4

### Phase 1 — Auth and Profiles ✅
**Completed:** 2026-12-07
**Verified:**
- Flyway migrations `V1` (`users`), `V2` (`user_profiles`), `V3` (`refresh_tokens`), `V4` (`skills` + `profile_skills` + 30 seeded skills) applied on local PostgreSQL 18.4 with Hibernate `ddl-auto: validate`
- `POST /api/v1/auth/register` (transactional `users` + `user_profiles`, BCrypt cost 12, `409` duplicate email), `/login`, `/refresh` (rotation + reuse detection), `/logout`, `GET /api/v1/auth/me`
- `GET/PUT /api/v1/users/me/profile`, public `GET /api/v1/users/{id}/profile`, public `GET /api/v1/skills`
- OpenAPI (`/v3/api-docs`, disabled in `prod`) and Bucket4j in-memory rate limiting on auth endpoints (`429`)
- Automated suite (`.\mvnw.cmd test`): **38/38 passed** (0 failures, 0 errors, 0 skipped)

---

## Known Issues & Test Constraints

| Issue | Severity | Notes |
|---|---|---|
| Docker / Testcontainers unavailable locally | MED | `application-test.yml` uses H2 (`MODE=PostgreSQL`, `ddl-auto: create-drop`, `flyway.enabled: false`) because Docker is not installed. Flyway SQL is verified directly against local PostgreSQL 18.4 (`dev` profile). |
| Flyway PostgreSQL 18.4 compatibility warning | LOW | Spring Boot 3.4.2 bundles Flyway 10.20.1 (tested up to PG 17); logs a non-blocking `WARN` on PG 18.4 and applies migrations cleanly. |
| IDE shows `Java: Ready (no project)` | LOW | Root workspace folder contains `rally-backend/pom.xml` nested one level down; Maven CLI (`mvnw.cmd`) builds and tests normally. |

---

## Pending Decisions

| # | Decision | Needed for | Notes |
|---|---|---|---|
| D2 | JWT signing algorithm | Phase 1 | **Approved:** `HS256` (`4817a74`) |
| D3 | Reapplication after rejection | Phase 3 | Proposed: allow via partial unique index on `PENDING` |
| D4 | Rejoining after leaving | Phase 3 | Proposed: allow via normal recruitment flow |
| D5 | Auto-reopen recruitment on departure | Phase 3 | Proposed: auto-reopen when count drops below `max_members` and rally is `ACTIVE` |
| D1, D9 | Redis timing & LiveKit hosting | Phase 7 / 8 | Deferred |

---

## Next Step

Implement and verify Phase 2 (`V5`, `V6`, `membership` core + `RallyAuthorizationService`, and `rally` management + discovery).
