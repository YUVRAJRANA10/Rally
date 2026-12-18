# Rally — Documentation Index

Entry point for developers and AI coding agents working on Rally.

## Mandatory Read Protocol (Before Any Task)

1. [plan.md](../plan.md) — Product vision, target use cases, MVP scope, and engineering principles.
2. **This file (`docs/README.md`)** — Locate authoritative engineering docs.
3. [docs/progress/PROGRESS.md](progress/PROGRESS.md) — Current phase, verified work, known issues, and next step.
4. **Inspect existing code** in the affected module(s) before making changes.

## Current Engineering Documents

| Document | Role |
|---|---|
| [plan.md](../plan.md) | Product vision, scope, and operating rules (owner-controlled). |
| [docs/architecture-review-v2.md](architecture-review-v2.md) | **Primary technical reference** (database rules, concurrency contract, module boundaries, security, phased roadmap, D2 HS256 approval). |
| [docs/rally-architecture-proposal.md](rally-architecture-proposal.md) | Initial v1 architecture proposal, diagrams, and REST endpoint catalog (where not superseded by v2). |
| [docs/architecture/meeting.md](architecture/meeting.md) | Phase 8 Rally Meet (LiveKit WebRTC) architecture, schema, REST & realtime contract. |
| [docs/progress/PROGRESS.md](progress/PROGRESS.md) | Live status of verified phases, tests, known issues, and next step. |

## Source-of-Truth Rules

* **v2 supersedes v1:** Where `rally-architecture-proposal.md` and `architecture-review-v2.md` differ, `architecture-review-v2.md` is authoritative.
* **Implemented migrations:** Flyway migrations under `rally-backend/src/main/resources/db/migration/` are append-only once applied (`V1`–`V16` applied to local PostgreSQL 18.4 `rally_test`, and `V16` ready for `rally` dev startup).
* **No silent architecture changes:** Surface conflicts between code and docs instead of silently diverging.
