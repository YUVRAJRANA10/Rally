# Rally — Architecture Review v2 + Documentation Strategy

> **Document type:** Architecture review and documentation strategy proposal.
> **Status:** Proposed. No implementation has begun. No files have been created or modified.
> **Based on:** `plan.md` and `docs/rally-architecture-proposal.md` (v1).
> **Scope:** Corrections, refinements, and documentation strategy. Not a redesign.

---

# PART A — Architecture Review v2

---

## A.1 Executive Recommendation

The initial proposal is architecturally sound. The core technology decisions — Java, Spring Boot, PostgreSQL, modular monolith, REST, WebSocket/STOMP, Redis deferred — are confirmed and require no revisitation.

This review focuses on **six specific correctness problems** in the initial proposal, all of which would surface as bugs or data integrity failures if implemented as written:

1. The application uniqueness constraint breaks reapplication history.
2. The open role `slots`/`is_filled` model cannot accurately track partial fills.
3. The membership uniqueness constraint breaks history and rejoin semantics.
4. `current_member_count` denormalization is correct in principle but needs an explicit maintenance contract.
5. The invitation uniqueness constraint prevents reinvitation after decline or expiry.
6. Concurrent invitation acceptance was not addressed alongside concurrent application acceptance.

Additionally, the initial folder structure is slightly over-scoped for a foundation phase — it shows the final state, not the incremental state. The dependency list includes `spring-boot-starter-websocket` on day one, which should be deferred. The module dependency map has one genuine coupling issue. The documentation strategy is new.

Nothing in this review changes the technology stack, deployment approach, or high-level module structure.

---

## A.2 Corrected Database and Business Rules

### A.2.1 Applications — The Reapplication Problem

**The issue in v1:**
The constraint `UNIQUE(rally_id, applicant_id)` on `applications` means only one row can ever exist for a given user–rally pair. The proposal simultaneously says rejected applicants may reapply. These two things are contradictory: you cannot insert a new application row if a previous one (even in REJECTED or WITHDRAWN state) already occupies the unique slot, unless you delete or overwrite it.

**What we need to decide:**

We need a model that satisfies all three of these requirements simultaneously:

- A user may not have more than one **active** (PENDING) application to the same rally at a time.
- History of previous applications (rejected, withdrawn) is preserved for the owner's awareness and audit trail.
- A rejected or withdrawn applicant may reapply.

**Recommendation: Partial unique index on PENDING status only.**

```sql
CREATE TABLE applications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id        UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    applicant_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    open_role_id    UUID REFERENCES open_roles(id) ON DELETE SET NULL,
    message         TEXT,
    status          VARCHAR(10) NOT NULL DEFAULT 'PENDING',
    reviewed_by     UUID REFERENCES users(id),
    reviewed_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_application_status
        CHECK (status IN ('PENDING','ACCEPTED','REJECTED','WITHDRAWN'))
);

-- Only one PENDING application per user per rally. Historical rows (REJECTED,
-- WITHDRAWN, ACCEPTED) are allowed to accumulate. This index enforces the
-- real invariant without preventing history.
CREATE UNIQUE INDEX uq_one_pending_application_per_user
    ON applications (rally_id, applicant_id)
    WHERE status = 'PENDING';
```

**Why a partial index, not a constraint?**
PostgreSQL `UNIQUE` constraints cannot be partial (conditional). A `CREATE UNIQUE INDEX ... WHERE` achieves the same enforcement at the database level and is the idiomatic PostgreSQL solution. Spring Data JPA will correctly throw a `DataIntegrityViolationException` when violated.

**Application history implications:**

- Multiple rows with `(rally_id, applicant_id)` are now allowed, as long as at most one is `PENDING`.
- The owner's application list view must filter or group by applicant to show the current state rather than all historical rows.
- An `ACCEPTED` row still uniquely corresponds to a membership record.

**Reapplication flow after rejection:**

1. Previous row: `status = REJECTED`. Exists in the table.
2. User submits a new application: new row `status = PENDING` inserted. No constraint violation.
3. Owner sees new pending application. Previous rejection is part of history.

**Duplicate click prevention:**
Two concurrent clicks of "Apply" from the same user now hit the partial unique index — the second `INSERT` fails with a constraint violation → `409 Conflict`. This still works correctly.

---

### A.2.2 Open Roles — Slots and Fill Tracking

**The issue in v1:**
`open_roles.slots` says how many openings exist. `is_filled` is a single boolean. This cannot represent:

- A role with 3 slots where 1 is filled and 2 remain.
- Knowing which members filled which roles.
- Accurately auto-closing a role when all its slots are taken.

**Analysis of Rally's actual requirement:**

Looking at `plan.md` carefully, Rally's core recruitment need is:

- A rally has defined roles/positions it is seeking.
- When a person is accepted, the team grows toward its `max_members` capacity.
- The UI shows "what roles are still open".

The `max_members` field on `rallies` is the ultimate capacity gate. Open roles are descriptive — they tell applicants what the team is looking for — but the actual enforcement of capacity is at the rally level, not the individual role level.

**Recommendation: Track filled slots with a count, not a boolean.**

```sql
CREATE TABLE open_roles (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id        UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    title           VARCHAR(80) NOT NULL,
    description     TEXT,
    slots_total     INT NOT NULL DEFAULT 1 CHECK (slots_total > 0),
    slots_filled    INT NOT NULL DEFAULT 0 CHECK (slots_filled >= 0),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_slots_not_exceeded CHECK (slots_filled <= slots_total)
);
```

**Derived state for the API:**

- `is_filled` → computed as `slots_filled >= slots_total`. Never stored; derived on read.
- `slots_available` → `slots_total - slots_filled`. Exposed in the API response.

**When a role is "assigned":**
When an application is accepted and the applicant selected a specific `open_role_id`, increment that role's `slots_filled` atomically within the same transaction that creates the membership and updates `current_member_count`.

```sql
UPDATE open_roles
SET slots_filled = slots_filled + 1
WHERE id = :openRoleId AND slots_filled < slots_total;
-- If 0 rows affected: role is full — throw ConflictException
```

**What if the applicant didn't specify a role?**
`open_role_id` on the application is nullable. If null on acceptance, no role slot is incremented — only the rally capacity counter moves. The owner accepts them generically without filling a specific role. This is intentional.

**Role assignment to members (optional enrichment):**
To show which member holds which role, store `role_id` on the membership row:

```sql
-- Addition to memberships table
open_role_id UUID REFERENCES open_roles(id) ON DELETE SET NULL
```

This is nullable because: (a) the owner membership has no role, and (b) generic acceptances have no role. This is **not mandatory for MVP** but is cheap to include since the column is nullable.

---

### A.2.3 Membership — History and Uniqueness

**The issue in v1:**
The constraint `UNIQUE(rally_id, user_id)` on `memberships` means a user who left and was re-invited can never have a second membership row. This permanently prevents rejoining. The proposal also includes `is_active` and `left_at`, implying soft-delete — but a hard unique constraint defeats the soft-delete approach.

**What we need:**

Three things must be true simultaneously:

- A user may not be an **active** member of the same rally twice.
- Membership history (left/removed record) must be preserved.
- Rejoining after leaving must be supported (or explicitly prevented — this needs a decision).

**Recommendation: Partial unique index on active memberships only.**

```sql
CREATE TABLE memberships (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id    UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role        VARCHAR(10) NOT NULL DEFAULT 'MEMBER',
    open_role_id UUID REFERENCES open_roles(id) ON DELETE SET NULL,  -- optional
    joined_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    left_at     TIMESTAMPTZ,
    is_active   BOOLEAN NOT NULL GENERATED ALWAYS AS (left_at IS NULL) STORED,

    CONSTRAINT chk_role_values CHECK (role IN ('OWNER', 'MEMBER'))
);

-- Only one active membership per user per rally.
-- Historical (inactive) rows are allowed to accumulate.
CREATE UNIQUE INDEX uq_one_active_membership_per_user
    ON memberships (rally_id, user_id)
    WHERE left_at IS NULL;
```

**Why use `left_at IS NULL` as the active condition instead of `is_active`?**
Using a generated column `is_active` derived from `left_at IS NULL` avoids maintaining two columns that must stay in sync. The generated column is always accurate. The partial index uses `left_at IS NULL` directly because PostgreSQL indexes do not support generated columns in `WHERE` clauses in all versions — `left_at IS NULL` is the safe form.

**Rejoining policy — decision required:**

> This is an open question. The database model supports rejoining (a user can have multiple membership rows as long as only one has `left_at IS NULL`). Whether the product _allows_ rejoining after leaving is a product decision, not a database decision. The recommendation is to **allow it** for now — the owner re-accepts them through the normal flow or sends a new invitation.

**Member removal vs. voluntary departure:**
Both result in setting `left_at = now()`. To distinguish reason, add an optional column:

```sql
departure_reason VARCHAR(20)  -- 'LEFT' | 'REMOVED' | 'BANNED' (future)
```

This is cheap, useful for audit/display, and nullable (owner's original membership has null).

---

### A.2.4 Member Count — Denormalization Decision

**The issue in v1:**
`rallies.current_member_count` is stored as a column. The proposal says to maintain it atomically. The alternative is to calculate it from `memberships WHERE is_active = TRUE`. Both approaches have tradeoffs.

**Analysis:**

| Approach                  | Read performance                        | Write complexity                                       | Consistency risk                               |
| ------------------------- | --------------------------------------- | ------------------------------------------------------ | ---------------------------------------------- |
| Stored counter            | O(1) — just read the column             | Must be updated in every membership-change transaction | Can drift from truth if a bug skips the update |
| Computed from memberships | O(N) but indexed — fast for small teams | No extra step needed                                   | Always accurate                                |

For Rally's scale (teams of 2–50), computing `COUNT(*) FROM memberships WHERE rally_id = ? AND left_at IS NULL` is very fast with the partial index. It is never going to be a performance problem.

**However, the counter serves a critical concurrency purpose:**
The `SELECT FOR UPDATE` on the rally row that serializes concurrent acceptance reads `current_member_count` to validate capacity. If the count is computed dynamically, the lock must include an `SELECT COUNT(*)` inside the same transaction — which is still correct but slightly more complex.

**Recommendation: Keep the denormalized counter, but add a database CHECK constraint as a safety net.**

The counter is not purely for performance — it is the value read under the lock during concurrent acceptance. It must be correct. The contract is:

- Every membership creation increments it in the same transaction.
- Every membership deactivation (`left_at = now()`) decrements it in the same transaction.
- The DB `CHECK (current_member_count <= max_members)` acts as a final guardrail.
- A periodic reconciliation query can detect drift during testing.

**Add a reconciliation invariant to testing:**

```sql
-- Should always return 0 rows if the counter is correct
SELECT r.id, r.current_member_count, COUNT(m.id) as actual_count
FROM rallies r
LEFT JOIN memberships m ON m.rally_id = r.id AND m.left_at IS NULL
GROUP BY r.id
HAVING r.current_member_count != COUNT(m.id);
```

This query becomes a test assertion that can be run after any recruitment operation.

---

### A.2.5 Invitations — Uniqueness Correction

**The issue in v1:**
`UNIQUE(rally_id, invitee_id)` on `invitations` means that after a user declines or an invitation expires, the owner can never invite them again — the old row blocks any new invitation.

**Recommendation: Partial unique index on PENDING invitations only.**

```sql
CREATE TABLE invitations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id        UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    invitee_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    invited_by      UUID NOT NULL REFERENCES users(id),
    message         TEXT,
    status          VARCHAR(10) NOT NULL DEFAULT 'PENDING',
    expires_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_invitation_status
        CHECK (status IN ('PENDING','ACCEPTED','DECLINED','EXPIRED'))
);

-- Only one pending invitation per user per rally.
-- Owners can re-invite after decline or expiry.
CREATE UNIQUE INDEX uq_one_pending_invitation_per_user
    ON invitations (rally_id, invitee_id)
    WHERE status = 'PENDING';
```

**An already-active member should not receive an invitation:**
This is enforced at the service layer, not at the database level — check for an active membership before creating the invitation.

---

### A.2.6 Concurrency Coverage — All Recruitment Paths

The initial proposal covered concurrent application acceptance. Three additional paths were not addressed:

**1. Concurrent invitation acceptance (two invitations to the last slot)**

Identical problem to concurrent application acceptance. Solution is identical:

```
BEGIN;
  SELECT ... FROM rallies WHERE id = ? FOR UPDATE;
  -- verify capacity
  SELECT ... FROM invitations WHERE id = ? FOR UPDATE;
  -- verify status = PENDING
  UPDATE invitations SET status = 'ACCEPTED';
  INSERT INTO memberships ...;
  UPDATE rallies SET current_member_count = current_member_count + 1;
  -- auto-close if full
COMMIT;
```

**2. Member leaving — decrement must be atomic**

```
BEGIN;
  SELECT ... FROM rallies WHERE id = ? FOR UPDATE;
  SELECT ... FROM memberships WHERE id = ? AND left_at IS NULL FOR UPDATE;
  -- verify membership is active, verify not the owner
  UPDATE memberships SET left_at = now(), departure_reason = 'LEFT';
  UPDATE rallies SET current_member_count = current_member_count - 1;
  -- if recruitment was auto-closed due to capacity: consider reopening
COMMIT;
```

> **Decision required:** When a member leaves, should recruitment automatically reopen if it was closed due to capacity? The plan implies yes ("recruitment closes when full"), but reopening on departure needs an explicit policy decision.

**3. Concurrent duplicate application submissions (same user, rapid double-click)**

Covered by the partial unique index on `PENDING` applications — the second `INSERT` hits the index and fails. Catch `DataIntegrityViolationException` → `409 Conflict`. ✅

**4. Ownership transfer (future)**

If ownership transfer is implemented, it must atomically:

1. Update the current owner's `memberships.role` to `MEMBER`.
2. Update the new owner's `memberships.role` to `OWNER`.
3. Update `rallies.owner_id`.

This must be a single transaction. No intermediate state where a rally has zero owners or two owners should exist.

---

## A.3 Recruitment and Membership State Machines (Corrected)

### Application State Machine (v2)

```mermaid
stateDiagram-v2
    [*] --> PENDING : Applicant submits\n(no active pending application exists)
    PENDING --> ACCEPTED : Owner accepts\n(within capacity + rally ACTIVE + recruitment OPEN)
    PENDING --> REJECTED : Owner rejects
    PENDING --> WITHDRAWN : Applicant withdraws

    ACCEPTED --> [*] : Membership record created
    REJECTED --> [*] : Row retained for history
    WITHDRAWN --> [*] : Row retained for history

    note right of PENDING
      Enforced by partial unique index:
      only one PENDING row per
      (rally_id, applicant_id).
      Previous REJECTED/WITHDRAWN
      rows are preserved as history.
    end note
```

**New reapplication path:**
After `REJECTED` or `WITHDRAWN`, the user submits a new application → new row inserted with `PENDING`. No constraint conflict because the partial index only blocks a second `PENDING` row.

### Membership State Machine (v2)

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : Created on acceptance,\ninvitation accept, or rally creation (owner)
    ACTIVE --> INACTIVE : Member leaves (LEFT)\nor is removed by owner (REMOVED)
    INACTIVE --> ACTIVE : Rejoins via new acceptance\nor new invitation (if policy allows)

    note right of ACTIVE
      Enforced by partial unique index on
      memberships WHERE left_at IS NULL.
      Multiple historical rows allowed.
      Only one active row per (rally_id, user_id).
    end note

    note right of INACTIVE
      left_at is set.
      is_active (generated column) = false.
      departure_reason = LEFT | REMOVED
    end note
```

### Rally Lifecycle (unchanged, clarified)

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : Created
    ACTIVE --> COMPLETED : Owner marks complete
    ACTIVE --> CANCELLED : Owner cancels

    COMPLETED --> ARCHIVED : Manual or future scheduled job
    CANCELLED --> ARCHIVED : Manual or future scheduled job

    note right of ACTIVE
      Workspace fully usable in ACTIVE.
      Workspace read-only in ARCHIVED.
      CANCELLED workspace accessible until ARCHIVED.
    end note
```

**Clarification:** `CANCELLED` does not mean the workspace immediately disappears. It means the project is abandoned but the team can still access the workspace (read task history, export resources) until it transitions to `ARCHIVED`. Archiving policy is deferred.

### Recruitment Lifecycle (unchanged, one addition)

```mermaid
stateDiagram-v2
    [*] --> OPEN : Rally created
    OPEN --> CLOSED : Capacity reached\nOR owner closes\nOR deadline passes\nOR project cancelled
    CLOSED --> OPEN : Owner explicitly reopens\n(only if current_member_count < max_members\nAND status = ACTIVE)
```

**Addition:** Auto-reopen on member departure. When a member leaves and `recruitment_status = CLOSED` because capacity was reached, the system should automatically set `recruitment_status = OPEN`. This is part of the leave/remove transaction. **Requires approval as a product decision.**

---

## A.4 Concurrency and Transaction Strategy (Complete)

This consolidates the concurrency strategy across all recruitment-related operations.

### The Principle

Every operation that changes `current_member_count` or transitions an application/invitation status must:

1. Lock the rally row with `SELECT FOR UPDATE`.
2. Validate all state preconditions **after** acquiring the lock.
3. Perform all state changes in a single transaction.
4. Never rely on pre-lock reads for capacity decisions.

### Transaction Map

| Operation          | Lock target | State checked under lock                                         | Changes made                                                                |
| ------------------ | ----------- | ---------------------------------------------------------------- | --------------------------------------------------------------------------- |
| Accept application | rally row   | count < max, rally ACTIVE, recruitment OPEN, application PENDING | application → ACCEPTED, INSERT membership, count++, maybe close recruitment |
| Accept invitation  | rally row   | count < max, rally ACTIVE, recruitment OPEN, invitation PENDING  | invitation → ACCEPTED, INSERT membership, count++, maybe close recruitment  |
| Remove member      | rally row   | membership is active, not the owner                              | membership left_at = now(), count--, maybe reopen recruitment               |
| Member leaves      | rally row   | membership is active, not the owner                              | membership left_at = now(), count--, maybe reopen recruitment               |
| Transfer ownership | rally row   | target is active member                                          | old owner role = MEMBER, new owner role = OWNER, rallies.owner_id updated   |

### Why Not Optimistic Locking (`@Version`) Here?

Optimistic locking works well when conflicts are rare and retrying the transaction is cheap and would succeed on retry. For capacity enforcement:

- Conflicts are **exactly** when you don't want to retry — the team is full.
- Retrying a full-capacity acceptance would fail again.
- `SELECT FOR UPDATE` serializes the conflict at the database level with one round-trip instead of optimistic attempt → exception → retry → fail again.

Optimistic locking is appropriate for concurrent task edits where retrying would likely succeed.

### Spring Boot Implementation Contract

```java
// In ApplicationService.acceptApplication():
@Transactional(isolation = Isolation.READ_COMMITTED)
public void acceptApplication(UUID rallyId, UUID applicationId, UUID reviewerId) {
    // 1. Lock rally row (this blocks concurrent acceptances)
    Rally rally = rallyRepository.findByIdWithLock(rallyId)
        .orElseThrow(() -> new NotFoundException("Rally not found"));

    // 2. Validate state AFTER acquiring lock — not before
    if (rally.getStatus() != RallyStatus.ACTIVE)
        throw new ConflictException("Rally is not active");
    if (rally.getRecruitmentStatus() != RecruitmentStatus.OPEN)
        throw new ConflictException("Recruitment is closed");
    if (rally.getCurrentMemberCount() >= rally.getMaxMembers())
        throw new ConflictException("Team is at capacity");

    // 3. Lock and validate application
    Application application = applicationRepository.findByIdWithLock(applicationId)
        .orElseThrow(() -> new NotFoundException("Application not found"));
    if (application.getStatus() != ApplicationStatus.PENDING)
        throw new ConflictException("Application is no longer pending");

    // 4. Apply changes
    application.accept(reviewerId);            // status = ACCEPTED
    membershipService.createMembership(rallyId, application.getApplicantId());
    rally.incrementMemberCount();              // count++, auto-close if full

    // 5. Notifications happen in same transaction
    notificationService.notifyAccepted(application);
    activityService.log(rally, "MEMBER_JOINED", application.getApplicantId());
}
```

The repository methods `findByIdWithLock` use `@Lock(LockModeType.PESSIMISTIC_WRITE)` in Spring Data JPA, which generates `SELECT ... FOR UPDATE`.

---

## A.5 Module Boundary Corrections

### A.5.1 Issue: `recruitment` → `membership` Coupling

The initial proposal has `recruitment` calling `membershipService.createMembership()` — which is correct. But it also has `rally → membership` as a dependency for the rally listing API, so that the member list can be shown. This is fine.

The genuine problem is a **potential circular path**: `membership` sends notifications → `notification` publishes to WebSocket → `chat` might be involved indirectly. This is not currently circular, but it is worth explicitly stating:

**Notification is a terminal dependency. It must never call back into any business domain.**

`notification` → `shared` only. Any module may call `notification`. `notification` calls nothing that owns business state.

### A.5.2 Merge Recommendation: `workspace` Is Too Thin Initially

The `workspace` module initially owns: resources, activity log, and a workspace overview endpoint. This is three things, none of which are complex.

**Proposal:** Keep `workspace` as a module but do not create it during foundation. Build it in Phase 4 when its features are implemented. Do not create empty placeholder packages.

### A.5.3 Clarification: `auth` → `profile`

The initial proposal shows `auth → profile` because registration creates a profile. This coupling is acceptable and intentional — registration creates both a `users` row and an initial `user_profiles` row in a single transaction. This is not a design flaw; it is a cohesion requirement for the registration operation.

However, once registered, `auth` should not read profile data. The dependency flows one way, at registration time only.

### A.5.4 Discovery — Part of `rally`, Not Separate

The initial proposal includes `DiscoveryController` and `DiscoveryService` as separate classes inside the `rally` module. These are fine as separate files within `rally`. They are not a separate module. Discovery is a query capability of the `rally` module. No change needed — just a clarification.

### A.5.5 Corrected Dependency Map

```
auth         → shared, (profile — registration only)
profile      → shared
rally        → shared
recruitment  → shared, rally, membership, notification
membership   → shared, notification
workspace    → shared, membership
task         → shared, membership, notification
chat         → shared, membership
notification → shared                        ← terminal, no domain deps
meeting      → shared, membership
```

**Rules enforced at code level:**

- No module imports another module's `@Repository` or `@Entity`.
- Modules communicate through the other module's `@Service` interface only.
- `notification` calls nothing that owns business state.
- `shared` owns nothing business-domain-specific.

---

## A.6 Practical Initial Folder Structure

This shows only what gets created **during each phase**. Do not create future packages as empty folders.

### Phase 0 — Foundation (what exists after setup)

```
rally-backend/
├── pom.xml
├── Dockerfile
├── docker-compose.yml
│
└── src/
    ├── main/
    │   ├── java/com/rally/
    │   │   ├── RallyApplication.java
    │   │   │
    │   │   ├── config/
    │   │   │   ├── SecurityConfig.java      # Filter chain, public paths, STATELESS
    │   │   │   └── WebConfig.java           # CORS configuration
    │   │   │
    │   │   └── shared/
    │   │       ├── exception/
    │   │       │   ├── ErrorResponse.java      # The JSON error envelope POJO
    │   │       │   ├── RallyException.java     # Base runtime exception
    │   │       │   ├── NotFoundException.java
    │   │       │   ├── ForbiddenException.java
    │   │       │   ├── ConflictException.java
    │   │       │   └── GlobalExceptionHandler.java  # @RestControllerAdvice
    │   │       └── security/
    │   │           ├── JwtService.java         # Token creation + validation
    │   │           ├── JwtAuthenticationFilter.java  # OncePerRequestFilter
    │   │           └── SecurityUtils.java      # getCurrentUserId() helper
    │   │
    │   └── resources/
    │       ├── application.yml
    │       ├── application-dev.yml
    │       ├── application-prod.yml
    │       └── db/migration/
    │           └── V1__create_users.sql
    │
    └── test/
        └── java/com/rally/
            ├── config/
            │   └── TestcontainersConfig.java  # Shared Testcontainers setup
            └── shared/
                └── GlobalExceptionHandlerTest.java
```

> [!NOTE]
> `WebSocketConfig.java` and `OpenApiConfig.java` are **not** created in Phase 0. WebSocket is added in Phase 5. OpenAPI is added in Phase 1 when the first endpoints exist.

### Phase 1 — Auth and Profiles (added structure)

```
├── config/
│   └── OpenApiConfig.java       # Added now that endpoints exist
│
├── auth/
│   ├── controller/
│   │   └── AuthController.java
│   ├── service/
│   │   └── AuthService.java
│   ├── repository/
│   │   └── RefreshTokenRepository.java
│   ├── domain/
│   │   ├── User.java
│   │   └── RefreshToken.java
│   └── dto/
│       ├── RegisterRequest.java
│       ├── LoginRequest.java
│       ├── AuthResponse.java
│       └── RefreshRequest.java
│
└── profile/
    ├── controller/
    │   └── ProfileController.java
    ├── service/
    │   └── ProfileService.java
    ├── repository/
    │   ├── ProfileRepository.java
    │   └── SkillRepository.java
    ├── domain/
    │   ├── UserProfile.java
    │   └── Skill.java
    └── dto/
        ├── ProfileResponse.java
        └── UpdateProfileRequest.java
```

### Phase 2 — Rally Management (added structure)

```
└── rally/
    ├── controller/
    │   └── RallyController.java    # Both CRUD and discovery live here
    ├── service/
    │   ├── RallyService.java
    │   └── RallyQueryService.java  # Discovery/filtering queries
    ├── repository/
    │   ├── RallyRepository.java
    │   └── OpenRoleRepository.java
    ├── domain/
    │   ├── Rally.java
    │   ├── RallyStatus.java
    │   ├── RecruitmentStatus.java
    │   ├── RallyCategory.java
    │   └── OpenRole.java
    └── dto/
        ├── CreateRallyRequest.java
        ├── RallyResponse.java
        └── RallySummaryResponse.java
```

### Phase 3 — Recruitment and Membership (added structure)

```
├── recruitment/
│   ├── controller/
│   │   ├── ApplicationController.java
│   │   └── InvitationController.java
│   ├── service/
│   │   ├── ApplicationService.java
│   │   └── InvitationService.java
│   ├── repository/
│   │   ├── ApplicationRepository.java
│   │   └── InvitationRepository.java
│   ├── domain/
│   │   ├── Application.java
│   │   ├── ApplicationStatus.java
│   │   ├── Invitation.java
│   │   └── InvitationStatus.java
│   └── dto/
│       ├── SubmitApplicationRequest.java
│       ├── ApplicationResponse.java
│       └── InvitationResponse.java
│
├── membership/
│   ├── service/
│   │   └── MembershipService.java
│   ├── repository/
│   │   └── MembershipRepository.java
│   ├── domain/
│   │   ├── Membership.java
│   │   └── MemberRole.java
│   └── dto/
│       └── MemberResponse.java
│
└── notification/
    ├── controller/
    │   └── NotificationController.java
    ├── service/
    │   └── NotificationService.java
    ├── repository/
    │   └── NotificationRepository.java
    ├── domain/
    │   ├── Notification.java
    │   └── NotificationType.java
    └── dto/
        └── NotificationResponse.java
```

### Phase 4 — Workspace and Tasks

```
├── workspace/
│   ├── controller/
│   │   └── WorkspaceController.java
│   ├── service/
│   │   ├── ResourceService.java
│   │   └── ActivityService.java
│   ├── repository/
│   │   ├── ResourceRepository.java
│   │   └── ActivityRepository.java
│   └── domain/
│       ├── Resource.java
│       └── ActivityEvent.java
│
└── task/
    ├── controller/
    │   └── TaskController.java
    ├── service/
    │   └── TaskService.java
    ├── repository/
    │   └── TaskRepository.java
    └── domain/
        ├── Task.java
        ├── TaskStatus.java
        └── TaskPriority.java
```

### Phase 5 — Chat and Realtime

```
├── config/
│   └── WebSocketConfig.java     # Added now — STOMP endpoint and broker
│
└── chat/
    ├── controller/
    │   ├── ChatRestController.java
    │   └── ChatWebSocketController.java
    ├── service/
    │   └── MessageService.java
    ├── repository/
    │   └── MessageRepository.java
    └── domain/
        └── Message.java
```

Also in Phase 5: add `RealtimePublisher.java` to the `notification` module for WebSocket push delivery.

---

## A.7 Dependency Corrections

### Foundation Dependencies (Phase 0 — project setup only)

| Dependency        | Artifact                                  | Reason                                          |
| ----------------- | ----------------------------------------- | ----------------------------------------------- |
| Spring Web        | `spring-boot-starter-web`                 | REST controllers, embedded Tomcat               |
| Spring Security   | `spring-boot-starter-security`            | JWT filter chain, security context              |
| Spring Data JPA   | `spring-boot-starter-data-jpa`            | Repositories, entity management, transactions   |
| PostgreSQL Driver | `postgresql`                              | JDBC connection                                 |
| Flyway            | `flyway-core`                             | Schema migrations from day one — prevents drift |
| Bean Validation   | `spring-boot-starter-validation`          | DTO validation                                  |
| JJWT              | `jjwt-api` + `jjwt-impl` + `jjwt-jackson` | JWT signing and parsing                         |
| Actuator          | `spring-boot-starter-actuator`            | `/actuator/health` for Docker healthchecks      |

### Testing (Phase 0)

| Dependency                | Artifact                           | Reason                             |
| ------------------------- | ---------------------------------- | ---------------------------------- |
| Spring Boot Test          | `spring-boot-starter-test`         | JUnit 5, Mockito, MockMvc, AssertJ |
| Testcontainers            | `testcontainers` + `junit-jupiter` | Testcontainer lifecycle management |
| Testcontainers PostgreSQL | `postgresql` (tc module)           | Real PostgreSQL in tests           |
| Spring Security Test      | `spring-security-test`             | `@WithMockUser`, `SecurityMockMvc` |

### Phase 1 (when endpoints exist)

| Dependency        | Artifact                              | Reason                                   |
| ----------------- | ------------------------------------- | ---------------------------------------- |
| Springdoc OpenAPI | `springdoc-openapi-starter-webmvc-ui` | API docs + Swagger UI during development |

### Phase 3 (when rate limiting is needed)

| Dependency | Artifact        | Reason                                             |
| ---------- | --------------- | -------------------------------------------------- |
| Bucket4j   | `bucket4j-core` | In-memory rate limiting. No Redis needed initially |

### Phase 5 (when WebSocket is built)

| Dependency       | Artifact                        | Reason                            |
| ---------------- | ------------------------------- | --------------------------------- |
| Spring WebSocket | `spring-boot-starter-websocket` | STOMP broker, chat, notifications |

> [!IMPORTANT]
> **Correction from v1:** `spring-boot-starter-websocket` was listed as a Phase 1 dependency. This is wrong — it is not needed until Phase 5 when chat and realtime features are implemented. Adding it early increases configuration surface without benefit.

### Phase 6+ (when genuinely needed)

| Dependency                       | Trigger                                         |
| -------------------------------- | ----------------------------------------------- |
| `spring-boot-starter-data-redis` | Multiple instances or token revocation at scale |
| LiveKit server SDK               | Meeting feature begins                          |
| `spring-boot-starter-mail`       | Email notifications if added                    |

### Explicitly Not Adding

| Library          | Reason                                                                          |
| ---------------- | ------------------------------------------------------------------------------- |
| Lombok           | Hides object structure from learners. Decided: exclude unless team requests it. |
| MapStruct        | Explicit DTO mapping is more readable while learning.                           |
| Spring Batch     | No batch processing in Rally.                                                   |
| Spring Cloud     | Not microservices.                                                              |
| Kafka / RabbitMQ | In-memory STOMP broker is sufficient for single instance.                       |
| Elasticsearch    | PostgreSQL FTS with GIN index is sufficient at Rally's scale.                   |

---

## A.8 Security Architecture Corrections and Clarifications

### A.8.1 JWT Access Token — What Claims to Include

```json
{
  "sub": "user-uuid",
  "email": "user@example.com",
  "iat": 1700000000,
  "exp": 1700000900
}
```

**Do not include roles in the JWT.** Rally's authorization is resource-level (is this user a member of _this rally_?), not role-based at the system level. Putting roles in the JWT creates stale data risk — if a user is removed from a rally, their token still claims membership until expiry. All membership checks hit the database, not the token. The JWT identifies _who_, the database determines _what they can access_.

### A.8.2 Resource-Level Authorization Pattern

```java
// RallyAuthorizationService — the single place that knows authorization rules
@Service
public class RallyAuthorizationService {

    public boolean isActiveMember(UUID rallyId, UUID userId) {
        return membershipRepository.existsByRallyIdAndUserIdAndLeftAtIsNull(rallyId, userId);
    }

    public boolean isOwner(UUID rallyId, UUID userId) {
        return membershipRepository.existsByRallyIdAndUserIdAndRoleAndLeftAtIsNull(
            rallyId, userId, MemberRole.OWNER);
    }
}

// Usage in controller via @PreAuthorize SpEL
@PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication.principal.userId)")
public void acceptApplication(@PathVariable UUID rallyId, ...) { ... }

@PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal.userId)")
public WorkspaceResponse getWorkspace(@PathVariable UUID rallyId) { ... }
```

This pattern:

- Centralizes all authorization rules.
- Hits the database on every authorization check — which is **correct** because membership can change between requests.
- Is Spring Security–native and testable with `@WithMockUser`.

### A.8.3 WebSocket Authentication — Concrete Protocol

The proposal outlined this correctly. Concretizing the Spring Boot implementation:

**Step 1: HTTP Upgrade (the handshake)**
The JWT filter already runs on the WebSocket upgrade HTTP request. If the token is missing or invalid, the upgrade is rejected with `401`. No STOMP connection is established.

**Step 2: STOMP CONNECT frame**
The client sends the JWT in a STOMP header:

```
CONNECT
Authorization:Bearer eyJhbGc...
```

**Step 3: `ChannelInterceptor` validates and sets principal**

```java
@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {
    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            String token = accessor.getFirstNativeHeader("Authorization");
            // validate token, extract userId
            accessor.setUser(new StompPrincipal(userId));
        }
        return message;
    }
}
```

**Step 4: Subscription validation**
When a client subscribes to `/topic/rally.{rallyId}.chat`, validate that the principal is an active member of that rally. Use `ChannelInterceptor` for `SUBSCRIBE` commands as well.

**Step 5: Message handler**
`@MessageMapping` methods receive the authenticated `Principal`. The handler always re-checks membership (never trusts the principal alone without a database check for sensitive operations).

### A.8.4 Refresh Token — Reuse Detection (Addition to v1)

The v1 proposal described token rotation (old token revoked on use). It did not address **reuse detection** — what happens when a stolen refresh token is used after the legitimate client has already rotated it.

**Reuse detection pattern:**

```
If a refresh token is presented and it is already REVOKED:
  - This indicates either a replay attack or a bug.
  - Revoke ALL refresh tokens for that user.
  - Force re-login.
```

Implementation: when `refresh_tokens.revoked = TRUE` is found (not expired — revoked), call `revokeAllForUser(userId)`. Log the event. Return `401`.

This is a low-cost addition that significantly improves the security posture of the refresh flow.

### A.8.5 CORS Configuration

```java
// WebConfig.java
@Configuration
public class WebConfig implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
            .allowedOrigins(frontendUrl)       // from env variable — not "*"
            .allowedMethods("GET","POST","PUT","PATCH","DELETE")
            .allowedHeaders("Authorization","Content-Type")
            .allowCredentials(false);          // We use Bearer tokens, not cookies
    }
}
```

**Never use `allowedOrigins("*")` with credentials.** Since we use Bearer tokens (not cookies), `allowCredentials(false)` is correct. The frontend origin must be set via environment variable, not hardcoded.

---

## A.9 Realtime Architecture — Clarifications

The v1 architecture is correct. Three additions:

### A.9.1 Subscription-to-Membership Mismatch

A client might have a valid JWT but no longer be a member of a rally (removed between connection and subscription). The `ChannelInterceptor` for `SUBSCRIBE` commands must check **current** membership in the database, not just the JWT.

```java
if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
    String destination = accessor.getDestination();
    UUID rallyId = extractRallyId(destination);
    UUID userId = getPrincipalUserId(accessor);

    if (rallyId != null && !rallyAuthz.isActiveMember(rallyId, userId)) {
        throw new MessagingException("Not a member of this rally");
    }
}
```

### A.9.2 Unread Chat Count — Add to Memberships

The v1 proposed `last_read_at` per user per rally for tracking unread messages. The natural place for this is a column on `memberships` (since memberships already represent the user–rally relationship):

```sql
-- Addition to memberships
last_read_at TIMESTAMPTZ  -- updated when user opens the chat
```

Unread count: `SELECT COUNT(*) FROM messages WHERE rally_id = ? AND created_at > :last_read_at AND is_deleted = FALSE`.

### A.9.3 Typing Indicators — Not Stored, Not Buffered

Confirmed: typing indicators are fire-and-forget. If the client disconnects mid-typing, the indicator expires naturally on the receiver side (client-side timeout of ~3 seconds with no new indicator event).

---

## A.10 Rally Meet — Confirmed

The LiveKit architecture from v1 is correct and requires no changes.

**Confirmed responsibilities:**

| Responsibility   | Owner                                                                                    |
| ---------------- | ---------------------------------------------------------------------------------------- |
| Meeting creation | Spring Boot creates room via LiveKit server SDK, inserts `meetings` row                  |
| Participant auth | Spring Boot generates a LiveKit JWT scoped to the room + participant identity            |
| Membership check | Spring Boot verifies active membership before issuing any LiveKit token                  |
| Media routing    | LiveKit Cloud — Spring Boot never sees media data                                        |
| Screen sharing   | LiveKit Cloud native feature — no backend change required                                |
| Meeting history  | Spring Boot — the `meetings` table with `started_at`, `ended_at`, participant list       |
| Token expiry     | LiveKit tokens are short-lived (1 hour max). Re-request via `/api/v1/meetings/{id}/join` |

**Deployment cost:**
LiveKit Cloud bills by participant-minute. A team of 5 on a 1-hour call = 5 × 60 = 300 participant-minutes. At \$0.006 per participant-minute, that is \$1.80 per call. Negligible at MVP scale.

**Self-hosted alternative:**
LiveKit is open-source and can run on a \$6/month VPS for small teams. Requires a server with low-latency network access and UDP port exposure. Feasible but adds operational complexity — recommend Cloud for MVP.

---

## A.11 Revised Implementation Roadmap

Each phase has a gate: nothing in the next phase begins until the gate is verified.

### Phase 0 — Foundation

**Objective:** Working Spring Boot application with database, security skeleton, error handling, and testing infrastructure. This is the base every subsequent phase builds on.

**Scope:**

- Spring Boot project initialized (Spring Initializr with Phase 0 dependencies only).
- `application.yml` with dev and prod profiles.
- PostgreSQL connection configured via environment variable.
- Flyway configured. First migration: `V1__create_users.sql`.
- `GlobalExceptionHandler` with standard error format.
- `JwtService` (token creation and validation — not yet used by any endpoint).
- `JwtAuthenticationFilter` registered but all paths effectively public (no protected endpoints yet).
- `GET /actuator/health` returns `{"status":"UP"}`.
- `docker-compose.yml` with Spring Boot + PostgreSQL for local development.
- Testcontainers base configuration.

**Deliverables:**

- Project builds and starts.
- Database migrations run on startup.
- `/actuator/health` → `200 {"status":"UP"}`.
- One integration test passes (application starts, health endpoint responds, Testcontainers connects to PostgreSQL).

**Gate:** All three deliverables verified before Phase 1.

---

### Phase 1 — Auth and Profiles

**Objective:** Complete authentication and user profile system.

**Dependencies:** Phase 0 complete.

**Scope:**

- Migrations: `V2__create_profiles_and_skills.sql`.
- `auth` module: register, login, refresh, logout.
- `profile` module: get own profile, update own profile, get public profile.
- `skills` table seeded with common skills (via Flyway data migration).
- BCrypt hashing (cost factor 12).
- Refresh token storage and rotation.
- Reuse detection: revoke all tokens on reuse attempt.
- JWT filter fully integrated — protected endpoints now require `Authorization: Bearer`.
- OpenAPI / Swagger UI added.
- Rate limiting on auth endpoints with Bucket4j.

**Tests required:**

- `AuthService` unit tests: register, login, refresh, logout, reuse detection.
- `AuthController` MockMvc tests: HTTP 201/200/401/409 responses.
- Integration test: register → login → access protected endpoint → refresh → logout.
- Security test: expired token → 401, tampered token → 401.
- Rate limit test: exceed login attempts → 429.

**Gate:** Full auth flow end-to-end. Protected endpoint returns 401 without token.

---

### Phase 2 — Rally Management and Discovery

**Objective:** Create, view, update, and discover rallies. Owner membership created on creation.

**Dependencies:** Phase 1 complete.

**Scope:**

- Migrations: `V3__create_rallies_and_roles.sql`, `V4__create_memberships.sql`.
- `rally` module: CRUD, status transitions, recruitment status transitions.
- Discovery: paginated search with filters (category, keyword, skills, status).
- PostgreSQL FTS with GIN index on `title || ' ' || description`.
- `membership` module: domain + repository only (no controller — membership is managed through recruitment).
- `RallyAuthorizationService` created with `isOwner()` and `isActiveMember()` methods.
- `@PreAuthorize` on owner-only endpoints.

**Tests required:**

- Discovery: filter by category, search by keyword, filter by skill, pagination.
- Create rally: owner membership automatically created.
- Update rally: returns 403 for non-owner.
- Status transition rules enforced.
- Authorization test: non-member gets public view, member gets full view.

**Gate:** Discovery returns correct results for all filter combinations. Owner-only endpoints return 403 for non-owners.

---

### Phase 3 — Recruitment

**Objective:** Full application and invitation lifecycle with concurrent safety.

**Dependencies:** Phase 2 complete.

**Scope:**

- Migrations: `V5__create_applications.sql`, `V6__create_invitations.sql`, `V7__create_notifications.sql`.
- `recruitment` module: applications and invitations with full lifecycle.
- `membership` module: controller for `GET /rallies/{id}/members`, leave, remove.
- `notification` module: persistence only (no WebSocket delivery yet — that is Phase 5).
- `ApplicationService.acceptApplication()` with `SELECT FOR UPDATE` concurrency pattern.
- `InvitationService.acceptInvitation()` with same pattern.
- Member departure transaction: `left_at`, decrement count, optionally reopen recruitment.
- Partial unique indexes on `applications` and `invitations`.
- Notifications created (but only persisted, not pushed, in this phase).

**Tests required:**

- **Concurrency test:** 5 threads accept applications for the last slot simultaneously → exactly 1 succeeds.
- Duplicate application rejected (concurrent double-submit → 409).
- Reapplication after rejection creates a new PENDING row.
- Invitation after decline creates a new PENDING invitation.
- Member count reconciliation invariant holds after every operation.
- Notification records created for: application received, accepted, rejected, invitation received.

**Gate:** Concurrency test passes consistently. Member count matches active membership count after all operations.

---

### Phase 4 — Workspace, Tasks, and Resources

**Objective:** Functional collaborative workspace for active members.

**Dependencies:** Phase 3 complete.

**Scope:**

- Migrations: `V8__create_tasks.sql`, `V9__create_resources.sql`, `V10__create_activity.sql`.
- `workspace` module: resources, activity log, workspace overview endpoint.
- `task` module: full task CRUD and status transitions.
- Activity events auto-created for significant workspace events.
- Authorization: all workspace endpoints require active membership.
- Task assignment notifications (persisted, not yet pushed).

**Tests required:**

- Non-member: 403 on all workspace endpoints.
- Task status transitions (TODO → IN_PROGRESS → DONE).
- Task assignment creates notification record.
- Activity event created on: member joined, task created, task completed, resource added.

**Gate:** Complete workspace accessible only to active members. Tasks manage correctly.

---

### Phase 5 — Chat, Realtime, and Notification Delivery

**Objective:** Working WebSocket chat, presence, typing indicators, and pushed notifications.

**Dependencies:** Phase 4 complete.

**Scope:**

- Add `spring-boot-starter-websocket` dependency.
- `WebSocketConfig.java` added to config.
- `chat` module: message persistence and WebSocket handlers.
- `RealtimePublisher` added to notification module for WebSocket push.
- Subscription interceptor: validates membership on subscribe.
- Message history via REST (cursor pagination).
- Typing indicators (ephemeral, in-memory, not persisted).
- `last_read_at` on memberships for unread tracking.
- Notifications now delivered via WebSocket as well as persisted.

**Tests required:**

- WebSocket integration test: send message, verify delivery to all subscribers.
- Non-member subscription to rally topic: rejected.
- Reconnection: REST history endpoint returns all messages since timestamp.
- Notification pushed via WebSocket on application events.
- Typing indicator not persisted to database.

**Gate:** Chat works end-to-end. Non-member cannot subscribe to rally topics.

---

### Phase 6 — Deployment and Real Users

**Objective:** Deployed and accessible to real users.

**Dependencies:** Phase 5 complete.

**Scope:**

- Multi-stage Dockerfile finalized.
- GitHub Actions CI: test on PR, deploy on merge to main.
- Deploy backend to Render.com.
- Deploy frontend to Vercel / Cloudflare Pages.
- Environment variable setup on Render.
- Structured JSON logging (Logback).
- Security headers configured.
- Load test: discovery endpoint handles 100 concurrent requests.
- End-to-end smoke test: full user journey from registration to chat.

**Gate:** A real external user completes the full journey (register → create rally → apply → accept → chat) without errors.

---

### Phase 7 — Redis (If Needed)

**Trigger:** Only if multi-instance deployment is required, or token revocation during active session becomes a business requirement.

**Scope:** Redis Pub/Sub as STOMP broker relay, Redis-backed Bucket4j for rate limiting persistence, optional token revocation.

---

### Phase 8 — Rally Meet

**Trigger:** After Phase 6 is stable and in real use.

**Scope:** LiveKit integration, meeting lifecycle, participant authorization, meeting history.

---

## A.12 Remaining Risks and Decisions Requiring Approval

### Open Decisions

| #       | Decision                                   | Recommended                                             | Alternative        | Status                |
| ------- | ------------------------------------------ | ------------------------------------------------------- | ------------------ | --------------------- |
| **D1**  | Redis timing                               | Defer to Phase 7                                        | Add in Phase 1     | **Requires approval** |
| **D2**  | JWT signing algorithm                      | HS256                                                   | RS256              | **Approved (HS256)**  |
| **D3**  | Reapplication after rejection              | Allow (new row)                                         | Block permanently  | **Requires approval** |
| **D4**  | Rejoining after leaving                    | Allow (new membership row via normal flow)              | Block permanently  | **Requires approval** |
| **D5**  | Auto-reopen recruitment when member leaves | Yes                                                     | Manual only        | **Requires approval** |
| **D6**  | Lombok                                     | Exclude                                                 | Include            | **Requires approval** |
| **D7**  | Member count auto-reopen trigger           | Reopen when count drops below max AND status was ACTIVE | Never auto-reopen  | **Requires approval** |
| **D8**  | Task comments                              | Defer from MVP                                          | Include in MVP     | Recommended: defer    |
| **D9**  | LiveKit Cloud vs. self-hosted              | Cloud (simpler)                                         | Self-hosted (free) | **Requires approval** |
| **D10** | Ownership transfer                         | Defer from MVP                                          | Include in MVP     | Recommended: defer    |

### Confirmed Decisions (No Further Approval Needed)

| Decision                                                          | Confirmed |
| ----------------------------------------------------------------- | --------- |
| Java + Spring Boot                                                | ✅        |
| PostgreSQL                                                        | ✅        |
| Modular monolith                                                  | ✅        |
| Package-by-feature                                                | ✅        |
| REST APIs                                                         | ✅        |
| WebSocket/STOMP                                                   | ✅        |
| BCrypt cost factor 12                                             | ✅        |
| Partial unique indexes for applications, memberships, invitations | ✅        |
| `SELECT FOR UPDATE` for concurrent acceptance                     | ✅        |
| Soft-delete for users, memberships                                | ✅        |
| Hard-delete for tasks (OK)                                        | ✅        |
| Notification persistence (not pure push)                          | ✅        |
| REST for message history, WebSocket for delivery                  | ✅        |
| Flyway for migrations from day one                                | ✅        |
| Testcontainers for integration tests                              | ✅        |
| Render.com for initial deployment                                 | ✅        |
| Do not include roles in JWT claims                                | ✅        |
| JWT signing algorithm: HS256 (D2)                                 | ✅        |

### Technical Risks

| Risk                                                               | Likelihood            | Impact | Mitigation                                                        |
| ------------------------------------------------------------------ | --------------------- | ------ | ----------------------------------------------------------------- |
| Bug in capacity enforcement allows over-capacity membership        | Low (single instance) | High   | `SELECT FOR UPDATE` + DB `CHECK` constraint + reconciliation test |
| Partial unique index not supported as expected by JPA              | Low                   | Medium | Test constraints explicitly in `@DataJpaTest`                     |
| WebSocket subscription validation skipped on fast reconnect        | Medium                | High   | `ChannelInterceptor` always validates; never trust client claims  |
| Refresh token theft (network interception)                         | Low                   | High   | HTTPS only; short access token TTL; reuse detection               |
| `is_active` generated column behavior misunderstood in JPA queries | Medium                | Medium | Test all membership queries; use `left_at IS NULL` in JPQL        |

---

# PART B — Documentation Strategy

---

## B.1 Recommended Documentation Folder Structure

```
Rally/
├── plan.md                          # Product vision, scope, engineering philosophy.
│                                    # Read-only for agents. Modified only by owners.
│
└── docs/
    ├── README.md                    # Documentation index. The entry point for every agent.
    │
    ├── architecture/
    │   ├── architecture-overview.md # System architecture, diagrams, tech decisions.
    │   ├── module-boundaries.md     # Module responsibilities, dependency rules, what each owns.
    │   ├── security.md              # Auth design, JWT, tokens, authorization patterns, CORS, rate limiting.
    │   ├── realtime.md              # WebSocket/STOMP design, topic naming, auth, reconnection.
    │   └── meeting.md               # LiveKit integration design. Created when Phase 8 begins.
    │
    ├── database/
    │   ├── schema.md                # Entity descriptions, ER diagram, table definitions, constraints.
    │   └── invariants.md            # Business rules enforced by the database. Kept separate to surface them clearly.
    │
    ├── api/
    │   └── conventions.md           # API standards: naming, errors, pagination, auth headers, versioning.
    │                                # Individual endpoint docs live in Swagger (auto-generated).
    │
    ├── adr/
    │   ├── ADR-001-framework.md
    │   ├── ADR-002-database.md
    │   ├── ADR-003-modular-monolith.md
    │   ├── ADR-004-auth-tokens.md
    │   ├── ADR-005-concurrency-strategy.md
    │   ├── ADR-006-realtime-architecture.md
    │   └── ADR-007-redis-deferral.md
    │
    ├── development/
    │   ├── conventions.md           # Naming conventions, coding standards, commit style.
    │   └── testing.md               # Testing strategy, test types, critical invariants, examples.
    │
    └── progress/
        └── PROGRESS.md              # Current phase, completed work, verified tests, next task, known issues.
```

**Total files: 14 (not counting the ADRs which grow incrementally).**

---

## B.2 Purpose and Scope of Each Document

| Document                                | Purpose                                                                  | Who reads it                                           | Who updates it                                       |
| --------------------------------------- | ------------------------------------------------------------------------ | ------------------------------------------------------ | ---------------------------------------------------- |
| `plan.md`                               | Product vision, scope, constraints. The "why".                           | Everyone before starting                               | Only project owners                                  |
| `docs/README.md`                        | Index to all other docs. What to read for what task.                     | Every agent on every task                              | Maintained when new docs are added                   |
| `architecture/architecture-overview.md` | High-level architecture, diagrams, tech stack decisions, deployment.     | Every agent                                            | On approved architectural changes                    |
| `architecture/module-boundaries.md`     | Module responsibilities, dependency rules, what belongs where            | Every agent implementing features                      | When module boundaries change                        |
| `architecture/security.md`              | Auth design, tokens, authorization patterns                              | Agents working on auth or security-sensitive features  | On security changes                                  |
| `architecture/realtime.md`              | WebSocket/STOMP design                                                   | Agents working on chat, notifications, presence        | On realtime changes                                  |
| `database/schema.md`                    | Full schema, ER diagram, DDL, constraints, indexes, deletion strategy    | Every agent touching data                              | On schema changes                                    |
| `database/invariants.md`                | Business rules that must be maintained. Concurrency rules.               | Every agent touching recruitment, membership, capacity | On business rule changes                             |
| `api/conventions.md`                    | Error format, pagination, naming, HTTP method rules                      | Every agent adding endpoints                           | On API convention changes                            |
| `adr/ADR-*.md`                          | Permanent record of significant architectural decisions                  | Before reopening a past decision                       | Decisions are immutable; create new ADR to supersede |
| `development/conventions.md`            | Naming standards, package conventions, commit format                     | Every agent writing code                               | Rarely; only when conventions change                 |
| `development/testing.md`                | Test strategy, invariants list, examples                                 | Agents writing tests                                   | On testing strategy changes                          |
| `progress/PROGRESS.md`                  | Current state of the project. What is done, tested, verified. Next step. | Every agent at the start of every task                 | After every phase and significant implementation     |

---

## B.3 Source-of-Truth Hierarchy

When two documents disagree, this hierarchy determines which is authoritative:

```
1. docs/adr/ADR-*.md         ← A locked ADR supersedes all other documents.
                                If an ADR says "HS256", that is the decision.

2. database/schema.md        ← The actual schema definition. Supersedes any
                                schema snippets in architecture-overview.md.

3. database/invariants.md    ← Business rules. Supersedes anything implied
                                by the schema alone.

4. architecture/security.md  ← Security decisions. Supersedes any security
                                notes in architecture-overview.md.

5. architecture/module-boundaries.md ← Module rules. Supersedes general
                                        architecture description.

6. architecture/architecture-overview.md ← General architecture.

7. plan.md                   ← Product scope and philosophy. Not a technical
                                spec. Supersedes nothing technical.
```

**Rule:** If code and documentation disagree, the agent must surface the conflict. It must not silently pick whichever is convenient. It must determine:

- Did the documentation fall behind the implementation? → Update the documentation.
- Did the implementation deviate from an approved decision? → Revert or create a new ADR.

---

## B.4 Mandatory Agent Context Protocol

Before starting **any** task, every agent must read in this order:

1. `plan.md` — product scope and constraints.
2. `docs/README.md` — learn what other documentation exists and where to find it.
3. `docs/progress/PROGRESS.md` — current phase, what is done, what is next.
4. Inspect the existing code in the affected module(s) before modifying them.

This four-step read takes a few seconds and prevents agents from: re-opening closed decisions, implementing duplicate logic, violating existing module boundaries, or misunderstanding the current state.

---

## B.5 Task-Specific Document Protocol

In addition to the mandatory reads, agents read these documents **based on what they are working on**:

| Task type                  | Additional reads before starting                                   |
| -------------------------- | ------------------------------------------------------------------ |
| Any database work          | `docs/database/schema.md` + `docs/database/invariants.md`          |
| Auth or security features  | `docs/architecture/security.md` + relevant ADRs (ADR-004, ADR-005) |
| Recruitment or membership  | `docs/database/invariants.md` (concurrency rules) + ADR-005        |
| API endpoints              | `docs/api/conventions.md`                                          |
| Chat or notifications      | `docs/architecture/realtime.md`                                    |
| Module boundary question   | `docs/architecture/module-boundaries.md`                           |
| Technology choice question | `docs/adr/` (find the relevant ADR)                                |
| Writing tests              | `docs/development/testing.md`                                      |
| Meeting feature            | `docs/architecture/meeting.md`                                     |

---

## B.6 Documentation Update Rules

**Update rules — when to update each document:**

| Document                   | Update trigger                                                                    | Update rule                                                                                 |
| -------------------------- | --------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------- |
| `PROGRESS.md`              | After every phase completes or significant implementation is verified             | Update current phase, completed items, next task. Never duplicate technical decisions here. |
| `schema.md`                | When the database schema changes (new migration)                                  | Update entity list, ER diagram, DDL, constraints to match the new migration.                |
| `invariants.md`            | When a business rule changes or is added                                          | Add or update the relevant rule. Never let invariants exist only in code comments.          |
| `module-boundaries.md`     | When a module is added, split, or its dependency rules change                     | Update the module map and dependency list.                                                  |
| `security.md`              | When an auth or authorization decision changes                                    | Update relevant section. Create new ADR if it's a major change.                             |
| `realtime.md`              | When WebSocket topics, auth approach, or persistence decisions change             | Update.                                                                                     |
| `api/conventions.md`       | When an API convention changes (not individual endpoints — those are in Swagger)  | Update the relevant convention.                                                             |
| `adr/*.md`                 | Never modified after ACCEPTED. Create a new ADR to supersede.                     | ADRs are append-only.                                                                       |
| `architecture-overview.md` | When the high-level architecture changes (new major component, deployment change) | Update diagrams and descriptions.                                                           |

**Rules against documentation churn:**

- Do not update `architecture-overview.md` when you add a minor endpoint.
- Do not update `api/conventions.md` when you follow an existing convention.
- Do not update `module-boundaries.md` when you add a new file inside an existing module.
- Do not update `ADR-*.md` ever — create a new one instead.

---

## B.7 ADR Format and Example

### ADR Format

```markdown
# ADR-NNN: [Short Title — What Was Decided]

**Date:** YYYY-MM-DD
**Status:** PROPOSED | ACCEPTED | SUPERSEDED BY ADR-NNN
**Deciders:** [Names or "Team"]

## Context

What situation required a decision? What constraints existed?
Keep this to 2-4 sentences.

## Decision

What was decided? Be specific.

## Reasoning

Why was this chosen over the alternatives?

## Alternatives Considered

| Alternative | Why rejected |
| ----------- | ------------ |
| Option B    | [Reason]     |
| Option C    | [Reason]     |

## Consequences

What becomes easier? What becomes harder? What is now constrained?

## Tradeoffs Accepted

What do we give up by making this decision?
```

### Example ADR

```markdown
# ADR-005: Pessimistic Locking for Concurrent Application Acceptance

**Date:** 2026-11-23
**Status:** ACCEPTED
**Deciders:** Team

## Context

Rally allows an owner to accept multiple pending applications. When two
concurrent requests attempt to accept applicants for the last available team
slot, without coordination, both could succeed — creating an over-capacity
membership that violates the fundamental team capacity guarantee.

## Decision

Use PostgreSQL `SELECT FOR UPDATE` on the `rallies` row at the start of
every application or invitation acceptance transaction. All capacity
validation and membership creation happens inside this locked transaction.

## Reasoning

The lock serializes concurrent acceptances. The first transaction acquires
the lock, validates capacity, creates the membership, and commits. The
second transaction acquires the lock after the first commits, reads the
updated count, finds the team full, and throws a ConflictException.
No over-capacity membership is ever created.

## Alternatives Considered

| Alternative                          | Why rejected                                                                                                |
| ------------------------------------ | ----------------------------------------------------------------------------------------------------------- |
| Optimistic locking (`@Version`)      | Retry logic would also fail (team still full after retry). Creates extra round-trips with no benefit.       |
| DB `CHECK` constraint alone          | Prevents the bad data but provides no clean error message and fails at commit time, not at validation time. |
| Application-level check without lock | Race condition window between check and insert. Incorrect under concurrent load.                            |

## Consequences

- Acceptance operations queue briefly under concurrent load (milliseconds).
- The pattern must be followed consistently in every recruitment-related transaction that changes member count.
- Tests must verify the invariant under concurrent conditions (see `testing.md`).

## Tradeoffs Accepted

Acceptance throughput is serialized per rally. For small teams (2–50 members),
this is never a performance concern.
```

---

## B.8 Progress Tracking Format

```markdown
# Rally — Development Progress

**Last updated:** YYYY-MM-DD
**Current phase:** Phase N — [Phase Name]
**Overall status:** [In Progress | Completed | Blocked]

---

## Current Task

[What is being worked on right now. One sentence.]

---

## Completed Phases

### Phase 0 — Foundation ✅

**Completed:** YYYY-MM-DD
**Verified:**

- [ ] Application starts without errors
- [ ] /actuator/health → {"status":"UP"}
- [ ] Flyway migrations run on startup
- [ ] Integration test passes (Testcontainers + PostgreSQL)

### Phase 1 — Auth and Profiles ✅

**Completed:** YYYY-MM-DD
**Verified:**

- [ ] Register → login → access protected endpoint → refresh → logout works end-to-end
- [ ] Protected endpoint returns 401 without token
- [ ] Expired token returns 401
- [ ] Refresh token rotation: used token revoked
- [ ] Reuse detection: all tokens revoked on reuse attempt
- [ ] Rate limiting on login: 429 after threshold

---

## In Progress

### Phase 3 — Recruitment

**Started:** YYYY-MM-DD
**Remaining:**

- [ ] InvitationService acceptance transaction
- [ ] Member departure transaction
- [ ] Concurrency test

---

## Known Issues

| Issue         | Severity       | Notes                              |
| ------------- | -------------- | ---------------------------------- |
| [Description] | [HIGH/MED/LOW] | [What is known, workaround if any] |

---

## Pending Decisions

Decisions blocking implementation or requiring discussion:

| #   | Decision                                    | Needed for |
| --- | ------------------------------------------- | ---------- |
| D5  | Auto-reopen recruitment on member departure | Phase 3    |

---

## Next Step

[Exactly one sentence: what the next agent or session should do.]
Example: "Implement InvitationService.acceptInvitation() with SELECT FOR UPDATE,
following the same pattern as ApplicationService.acceptApplication()."
```

**Rules for PROGRESS.md:**

- It records **what is verified**, not what is written.
- Never say "implemented" without also saying it was tested.
- Never copy architecture decisions here — link to the relevant doc instead.
- Never let it grow to more than ~150 lines. Remove completed phases to an archive if needed.

---

## B.9 Rules Against Duplication, Staleness, and Contradiction

### Duplication prevention

| Rule                                     | How it works                                                                                  |
| ---------------------------------------- | --------------------------------------------------------------------------------------------- |
| Schema exists in one place               | `database/schema.md` owns schema. `architecture-overview.md` has an ER diagram only — no DDL. |
| Security rules exist in one place        | `architecture/security.md`. Not in `architecture-overview.md`.                                |
| API conventions in one place             | `api/conventions.md`. Individual endpoints documented by Swagger.                             |
| ADRs are immutable                       | Never restate a decision in prose elsewhere. Reference the ADR.                               |
| Progress does not duplicate architecture | PROGRESS.md says "phase done". It does not re-explain how auth works.                         |

### Staleness prevention

| Rule                                       | Enforcement                                                       |
| ------------------------------------------ | ----------------------------------------------------------------- |
| Schema update always accompanies migration | A Flyway migration and a `schema.md` update are created together. |
| No "TODO: update docs" comments in code    | Update the doc now or note it in PROGRESS.md as a known issue.    |
| ADRs reference the docs they inform        | Each ADR lists which docs were updated when it was accepted.      |
| Agents check for doc–code mismatches       | Mandatory: surface conflicts rather than silently pick one.       |

### Contradiction resolution

If two docs contradict:

1. Find the ADR that covers the topic.
2. The ADR is authoritative.
3. Correct the non-authoritative document.
4. Note the correction in PROGRESS.md if significant.

If no ADR covers it, the more specific document wins (e.g., `security.md` over `architecture-overview.md` on a security question). Create an ADR to formalize it.

---

## B.10 Minimal Documentation Set for the Initial Repository

What must exist before Phase 0 implementation begins:

| Document                                     | Contents required before coding                                                               |
| -------------------------------------------- | --------------------------------------------------------------------------------------------- |
| `docs/README.md`                             | The index. Links to all other docs. The agent read protocol.                                  |
| `docs/architecture/architecture-overview.md` | High-level diagram, tech stack verdict, module list (brief).                                  |
| `docs/architecture/module-boundaries.md`     | Module table (owns/does not own), dependency rules.                                           |
| `docs/architecture/security.md`              | JWT design, auth flow, authorization pattern, WebSocket auth.                                 |
| `docs/database/schema.md`                    | Full corrected DDL from this review. ER diagram.                                              |
| `docs/database/invariants.md`                | The capacity rule, membership uniqueness rule, application state rules, concurrency contract. |
| `docs/api/conventions.md`                    | Error format, pagination format, naming conventions.                                          |
| `docs/adr/ADR-001` through `ADR-007`         | One ADR per major confirmed decision.                                                         |
| `docs/development/testing.md`                | Test strategy, critical invariants list, example tests.                                       |
| `docs/development/conventions.md`            | Package naming, file naming, DTO naming, commit format.                                       |
| `docs/progress/PROGRESS.md`                  | Initial state: Phase 0 not started. All decisions pending. Next step: Phase 0.                |

What should **not** exist yet:

- `docs/architecture/realtime.md` — created when Phase 5 begins.
- `docs/architecture/meeting.md` — created when Phase 8 begins.

---

# PART C — Final Decision Checklist

## C.1 Already Confirmed (No Approval Needed)

- [x] Java + Spring Boot
- [x] PostgreSQL
- [x] Modular monolith
- [x] Package-by-feature structure
- [x] REST APIs with `/api/v1` prefix
- [x] WebSocket/STOMP for realtime (Phase 5)
- [x] BCrypt cost factor 12
- [x] Partial unique index for applications (WHERE status = 'PENDING')
- [x] Partial unique index for memberships (WHERE left_at IS NULL)
- [x] Partial unique index for invitations (WHERE status = 'PENDING')
- [x] `SELECT FOR UPDATE` on rally row for concurrent acceptance
- [x] `open_roles.slots_total` + `slots_filled` counter model
- [x] Soft-delete for users and memberships (`left_at` / `is_active`)
- [x] Notification persistence (not pure push)
- [x] Render.com for initial deployment
- [x] Vercel / Cloudflare Pages for frontend
- [x] Flyway for migrations from day one
- [x] Testcontainers for integration tests
- [x] Do not include roles in JWT claims
- [x] JWT signing algorithm: HS256 (D2 — approved)
- [x] Refresh token rotation on use
- [x] Reuse detection: revoke all tokens on reuse
- [x] LiveKit for video meetings (later phase)
- [x] Documentation folder structure as proposed in Part B
- [x] ADR format as proposed in Part B

## C.2 Requires Approval Before Implementation

| #      | Decision                                   | Recommended           | Alternative                    |
| ------ | ------------------------------------------ | --------------------- | ------------------------------ |
| **D1** | Redis timing                               | Defer to Phase 7      | Add in Phase 1                 |
| **D2** | JWT algorithm                              | HS256 (**Approved**)  | RS256                          |
| **D3** | Reapplication after rejection              | Allow (new row)       | Block permanently              |
| **D4** | Rejoining after leaving                    | Allow via normal flow | Block permanently              |
| **D5** | Auto-reopen recruitment when member leaves | Yes                   | Manual only                    |
| **D6** | Lombok                                     | Exclude               | Include                        |
| **D7** | Ownership transfer                         | Defer from MVP        | Include in MVP                 |
| **D9** | LiveKit Cloud vs. self-hosted              | Cloud                 | Self-hosted (free but complex) |

## C.3 Deferred — Decided Later

| Item                                        | When to decide                |
| ------------------------------------------- | ----------------------------- |
| Task comments                               | Before Phase 4                |
| Email notifications                         | Before Phase 6 (deployment)   |
| Archived workspace policy (read-only rules) | Before Phase 6                |
| `departure_reason` column on memberships    | Before Phase 3 implementation |
| Redis (D1)                                  | Phase 7 trigger conditions    |
| Self-hosted LiveKit                         | Phase 8 planning              |

---

> [!NOTE]
> This document is a **proposal**, not an implementation instruction. No files have been created, modified, or deleted. The decisions in Part C.2 require explicit approval before any code is written. The documentation structure in Part B requires approval before any documentation files are created.
