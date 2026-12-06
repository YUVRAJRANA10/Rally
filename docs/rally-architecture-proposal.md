# Rally — Architecture Proposal

> **Status:** Proposed. No implementation has begun. All decisions require approval before code is written.

---

## 1. Executive Recommendation

The proposed stack of **Java + Spring Boot + PostgreSQL + modular monolith** is the correct choice for Rally. It is not the simplest possible choice, but it is the right one given the product's specific complexity: multi-step recruitment workflows, concurrent membership enforcement, real-time collaboration, resource-level authorization, and a persistent workspace model.

Here is the summary verdict on each proposed technology:

| Technology       | Verdict                      | Reason                                                                                            |
| ---------------- | ---------------------------- | ------------------------------------------------------------------------------------------------- |
| Java             | ✅ Confirmed                 | Strong typing, mature ecosystem, excellent concurrency tools                                      |
| Spring Boot      | ✅ Confirmed                 | Best-in-class ecosystem for exactly these requirements                                            |
| PostgreSQL       | ✅ Confirmed                 | Relational consistency, row-level locking, transactions — required                                |
| Modular monolith | ✅ Confirmed                 | Right size for this team and this problem                                                         |
| REST APIs        | ✅ Confirmed                 | Standard, teachable, appropriate                                                                  |
| Spring Security  | ✅ Confirmed                 | Integrates with everything else in the stack                                                      |
| WebSocket/STOMP  | ✅ Confirmed                 | First-class Spring support; appropriate for chat, presence, notifications                         |
| Redis            | ⚠️ Deferred                  | Not needed immediately; introduce when WebSocket scaling or token revocation is proven to need it |
| LiveKit          | ✅ Confirmed for later phase | Correct choice; defer until workspace/chat/tasks are stable                                       |

The one area that requires a deliberate decision is **Redis timing**. The proposal below argues for deferring Redis to Phase 3, introducing it only when a concrete problem (token revocation at scale, presence across server instances) actually requires it.

---

## 2. Architecture Decisions and Rationale

### 2.1 Why Java + Spring Boot

Spring Boot is not chosen because it is popular. It is chosen because Rally's exact problem set maps onto its built-in capabilities:

- **Spring Security** handles JWT auth filters, method-level authorization, and WebSocket security without reinventing them.
- **Spring Data JPA** handles the complex relational model with relationships, lazy loading, and custom queries.
- **Spring WebSocket + STOMP** provides a message-broker-backed realtime layer that integrates with Spring Security — this is non-trivial to build from scratch.
- **Spring Transactions** with PostgreSQL advisory locks gives precise control over concurrent recruitment acceptance.
- **Flyway** provides schema migration with the repeatability a team project requires.
- **Testcontainers** makes real database integration tests trivial.

The alternative most worth evaluating is **Node.js + NestJS**. It would handle realtime more lightly, but NestJS's ORM story (TypeORM/Prisma) is significantly weaker for the relational modeling Rally requires, and its concurrent transaction model is harder to reason about correctly.

**Decision: Java + Spring Boot. Confirmed.**

### 2.2 Why PostgreSQL

Rally's data model is inherently relational:

- Memberships depend on applications, which depend on rallies, which depend on users.
- Capacity enforcement requires atomic `UPDATE WHERE current_count < max` semantics.
- Row-level locking (`SELECT FOR UPDATE`) is required for concurrent applicant acceptance.
- Foreign key constraints and `CHECK` constraints are needed for integrity.

MongoDB or a document store would make capacity enforcement and referential integrity substantially harder. There is no document-oriented benefit that justifies that trade.

**Decision: PostgreSQL. Confirmed.**

### 2.3 Why Modular Monolith

Microservices require: separate deployments, network calls between services, distributed tracing, service discovery, independent databases, and significantly more DevOps overhead. Rally is a student-deployed product with two or three developers. Microservices would double the operational work before the first user logs in.

A modular monolith gives:

- **Module boundaries enforced by code** (packages, interfaces) instead of network hops.
- **Shared transactions** across modules — critical for membership creation after application acceptance.
- **Simple deployment** — one JAR, one Docker image.
- **Straightforward debugging** — one JVM, one log stream.
- **Extractable later** — if one module genuinely needs to scale independently, it can be extracted. This almost certainly will never happen at this scale.

**Decision: Modular monolith. Confirmed.**

### 2.4 Redis — Deferred

Redis is proposed for three possible use cases:

1. **Refresh token revocation** — Storing revoked token JTIs.
2. **Presence tracking** — Online/offline state across clients.
3. **WebSocket session scaling** — STOMP broker relay if running multiple server instances.

For the MVP with a single backend instance:

- Refresh token revocation can be handled in PostgreSQL with a `revoked_tokens` table.
- Presence can use an in-memory map (fine for single instance).
- STOMP with the in-memory broker works without Redis.

Redis becomes necessary the moment you run more than one backend instance, or when token revocation at scale makes PostgreSQL the bottleneck. That is a Phase 3 concern.

**Decision: Defer Redis to Phase 3. Proposed — requires approval.**

### 2.5 WebSocket/STOMP vs. Server-Sent Events

SSE covers one-way server-to-client push (notifications) but cannot handle bidirectional chat or typing indicators without a separate POST channel. STOMP over WebSocket is bidirectional, integrates with Spring Security, and Spring Boot has first-class support for it.

**Decision: WebSocket/STOMP. Confirmed.**

---

## 3. System Architecture Diagrams

### 3.1 High-Level Architecture

```mermaid
flowchart TD
    subgraph Client["Client Layer"]
        WEB["React Frontend\n(Vite)"]
    end

    subgraph Backend["Spring Boot — Modular Monolith"]
        API["REST API Layer\n(Controllers)"]
        WS["WebSocket/STOMP\nLayer"]
        SEC["Spring Security\n(JWT + WS Auth)"]
        MODS["Business Modules\n(auth · profile · rally · recruitment\nmembership · workspace · task\nchat · notification · meeting)"]
        SHARED["Shared Kernel\n(exceptions · validation · events\nutils · base types)"]
    end

    subgraph Data["Data Layer"]
        PG[("PostgreSQL\n(primary store)")]
        REDIS[("Redis\n(Phase 3:\ntoken revocation\npresence / broker relay)")]
    end

    subgraph External["External Services"]
        LIVEKIT["LiveKit\n(video meetings — later phase)"]
        SMTP["Email / SMTP\n(notifications — optional)"]
    end

    WEB -- "HTTPS REST" --> API
    WEB -- "WSS STOMP" --> WS
    API --> SEC
    WS --> SEC
    SEC --> MODS
    MODS --> SHARED
    MODS --> PG
    MODS -.-> REDIS
    MODS -.-> LIVEKIT
    MODS -.-> SMTP
```

### 3.2 Backend Component Diagram

```mermaid
flowchart LR
    subgraph auth["auth module"]
        AuthController
        AuthService
        JwtService
        RefreshTokenRepo
    end

    subgraph profile["profile module"]
        ProfileController
        ProfileService
        SkillRepo
    end

    subgraph rally["rally module"]
        RallyController
        RallyService
        RallyRepo
        RoleRepo
    end

    subgraph recruitment["recruitment module"]
        ApplicationController
        ApplicationService
        InvitationService
        ApplicationRepo
    end

    subgraph membership["membership module"]
        MembershipService
        MembershipRepo
    end

    subgraph workspace["workspace module"]
        WorkspaceController
        ResourceService
        ActivityService
    end

    subgraph task["task module"]
        TaskController
        TaskService
        TaskRepo
    end

    subgraph chat["chat module"]
        ChatController
        MessageService
        MessageRepo
    end

    subgraph notification["notification module"]
        NotificationService
        NotificationRepo
        RealtimePublisher
    end

    subgraph shared["shared kernel"]
        Events
        Exceptions
        Security
        Pagination
    end

    recruitment --> membership
    recruitment --> rally
    recruitment --> notification
    membership --> notification
    task --> membership
    task --> notification
    chat --> membership
    workspace --> membership
    auth --> profile
    rally --> membership
```

### 3.3 HTTP Request Lifecycle

```mermaid
sequenceDiagram
    participant C as Client
    participant F as JWT Filter
    participant SC as SecurityContext
    participant Ctrl as Controller
    participant Svc as Service
    participant DB as PostgreSQL

    C->>F: POST /api/v1/applications (Bearer token)
    F->>F: Validate JWT signature + expiry
    F->>SC: Set Authentication (userId, roles)
    F->>Ctrl: Forward request
    Ctrl->>Ctrl: @PreAuthorize check
    Ctrl->>Svc: submitApplication(rallyId, dto)
    Svc->>DB: SELECT rally FOR UPDATE (capacity check)
    DB-->>Svc: Rally row locked
    Svc->>DB: INSERT application
    DB-->>Svc: OK
    Svc->>DB: COMMIT
    Svc-->>Ctrl: ApplicationResponseDto
    Ctrl-->>C: 201 Created
```

### 3.4 Realtime Event Lifecycle (Chat Message)

```mermaid
sequenceDiagram
    participant C1 as Client (sender)
    participant WS as STOMP Broker
    participant ChatSvc as ChatService
    participant DB as PostgreSQL
    participant C2 as Client (recipient)

    C1->>WS: SEND /app/rally.{rallyId}.chat
    WS->>WS: Authenticate principal from WS session
    WS->>ChatSvc: handleChatMessage(rallyId, message)
    ChatSvc->>ChatSvc: Verify sender is member of rally
    ChatSvc->>DB: INSERT message
    DB-->>ChatSvc: Saved message with ID + timestamp
    ChatSvc->>WS: convertAndSend /topic/rally.{rallyId}.chat
    WS-->>C1: Message echo
    WS-->>C2: New message
```

---

## 4. Backend Module Boundaries

Each module is a **business domain**, not a technical layer. Modules communicate through service interfaces, not by calling each other's repositories.

### Module Map

| Module         | Owns                                                       | Does NOT touch                   |
| -------------- | ---------------------------------------------------------- | -------------------------------- |
| `auth`         | User credentials, JWT, refresh tokens                      | Profile data, Rally logic        |
| `profile`      | User profile, skills, links                                | Auth credentials                 |
| `rally`        | Rally entity, project lifecycle, required roles            | Applications, Membership details |
| `recruitment`  | Applications, invitations                                  | Workspace, chat, tasks           |
| `membership`   | Team membership, roles, permissions                        | Recruitment logic                |
| `workspace`    | Resources, activity log, project overview                  | Tasks, chat                      |
| `task`         | Tasks, assignments, task status                            | Chat messages                    |
| `chat`         | Messages, unread state                                     | Tasks, resources                 |
| `notification` | Notification records, delivery                             | Business logic of any domain     |
| `meeting`      | Meeting sessions, LiveKit tokens                           | Media transport                  |
| `shared`       | Base types, exceptions, pagination, events, security utils | Nothing — no upward dependencies |

### Dependency Rules

```
auth        → shared
profile     → shared
rally       → shared, profile (read-only via service interface)
recruitment → shared, rally, membership, notification
membership  → shared, notification
workspace   → shared, membership
task        → shared, membership, notification
chat        → shared, membership
notification→ shared
meeting     → shared, membership
```

**Golden rule:** No module imports another module's `repository`. It may call another module's `service` only through a defined interface. The `shared` kernel has zero module dependencies.

---

## 5. Recommended Folder and File Structure

```
rally-backend/
├── src/
│   └── main/
│       ├── java/
│       │   └── com/rally/
│       │       ├── RallyApplication.java          # Entry point. @SpringBootApplication
│       │       │
│       │       ├── shared/                        # Shared kernel — no business logic
│       │       │   ├── exception/
│       │       │   │   ├── RallyException.java    # Base checked/runtime exception
│       │       │   │   ├── NotFoundException.java
│       │       │   │   ├── ForbiddenException.java
│       │       │   │   ├── ConflictException.java
│       │       │   │   └── GlobalExceptionHandler.java  # @RestControllerAdvice
│       │       │   ├── pagination/
│       │       │   │   ├── PageRequest.java       # Wrapper — avoids leaking Spring types
│       │       │   │   └── PagedResponse.java     # Standard API page envelope
│       │       │   ├── security/
│       │       │   │   ├── SecurityUtils.java     # getCurrentUserId() helper
│       │       │   │   └── RallyUserDetails.java  # UserDetails implementation
│       │       │   ├── event/
│       │       │   │   └── DomainEvent.java       # Marker interface for internal events
│       │       │   └── validation/
│       │       │       └── ValidSkillList.java    # Custom constraint annotations
│       │       │
│       │       ├── config/                        # All Spring configuration
│       │       │   ├── SecurityConfig.java        # Spring Security filter chain
│       │       │   ├── WebSocketConfig.java       # STOMP endpoint + broker
│       │       │   ├── WebConfig.java             # CORS configuration
│       │       │   ├── JpaConfig.java             # Auditing, naming strategy
│       │       │   └── OpenApiConfig.java         # Springdoc config
│       │       │
│       │       ├── auth/
│       │       │   ├── controller/
│       │       │   │   └── AuthController.java    # /api/v1/auth/*
│       │       │   ├── service/
│       │       │   │   ├── AuthService.java       # Register, login, refresh, logout
│       │       │   │   └── JwtService.java        # Token creation, validation, claims
│       │       │   ├── repository/
│       │       │   │   └── RefreshTokenRepository.java
│       │       │   ├── domain/
│       │       │   │   ├── User.java              # @Entity — credentials only
│       │       │   │   └── RefreshToken.java      # @Entity
│       │       │   └── dto/
│       │       │       ├── RegisterRequest.java
│       │       │       ├── LoginRequest.java
│       │       │       ├── AuthResponse.java
│       │       │       └── RefreshRequest.java
│       │       │
│       │       ├── profile/
│       │       │   ├── controller/
│       │       │   │   └── ProfileController.java # /api/v1/users/{id}/profile
│       │       │   ├── service/
│       │       │   │   └── ProfileService.java
│       │       │   ├── repository/
│       │       │   │   ├── ProfileRepository.java
│       │       │   │   └── SkillRepository.java
│       │       │   ├── domain/
│       │       │   │   ├── UserProfile.java       # @Entity — 1:1 with User
│       │       │   │   └── Skill.java             # @Entity — skill catalog
│       │       │   └── dto/
│       │       │       ├── ProfileResponse.java
│       │       │       └── UpdateProfileRequest.java
│       │       │
│       │       ├── rally/
│       │       │   ├── controller/
│       │       │   │   ├── RallyController.java   # /api/v1/rallies
│       │       │   │   └── DiscoveryController.java # /api/v1/rallies?search=...
│       │       │   ├── service/
│       │       │   │   ├── RallyService.java      # Create, update, lifecycle
│       │       │   │   └── DiscoveryService.java  # Search, filter, paginate
│       │       │   ├── repository/
│       │       │   │   ├── RallyRepository.java
│       │       │   │   └── OpenRoleRepository.java
│       │       │   ├── domain/
│       │       │   │   ├── Rally.java             # @Entity
│       │       │   │   ├── RallyStatus.java       # enum: ACTIVE, COMPLETED, CANCELLED, ARCHIVED
│       │       │   │   ├── RecruitmentStatus.java # enum: OPEN, CLOSED
│       │       │   │   ├── OpenRole.java          # @Entity — required role in a rally
│       │       │   │   └── RallyCategory.java     # enum: HACKATHON, ACADEMIC, STARTUP, OPEN_SOURCE
│       │       │   └── dto/
│       │       │       ├── CreateRallyRequest.java
│       │       │       ├── UpdateRallyRequest.java
│       │       │       ├── RallyResponse.java
│       │       │       └── RallySummaryResponse.java  # Lightweight for discovery listing
│       │       │
│       │       ├── recruitment/
│       │       │   ├── controller/
│       │       │   │   ├── ApplicationController.java  # /api/v1/rallies/{id}/applications
│       │       │   │   └── InvitationController.java
│       │       │   ├── service/
│       │       │   │   ├── ApplicationService.java
│       │       │   │   └── InvitationService.java
│       │       │   ├── repository/
│       │       │   │   ├── ApplicationRepository.java
│       │       │   │   └── InvitationRepository.java
│       │       │   ├── domain/
│       │       │   │   ├── Application.java            # @Entity
│       │       │   │   ├── ApplicationStatus.java      # enum: PENDING, ACCEPTED, REJECTED, WITHDRAWN
│       │       │   │   ├── Invitation.java             # @Entity
│       │       │   │   └── InvitationStatus.java       # enum: PENDING, ACCEPTED, DECLINED, EXPIRED
│       │       │   └── dto/
│       │       │       ├── SubmitApplicationRequest.java
│       │       │       ├── ApplicationResponse.java
│       │       │       └── ReviewApplicationRequest.java
│       │       │
│       │       ├── membership/
│       │       │   ├── service/
│       │       │   │   └── MembershipService.java      # createMembership, removeMember, etc.
│       │       │   ├── repository/
│       │       │   │   └── MembershipRepository.java
│       │       │   ├── domain/
│       │       │   │   ├── Membership.java             # @Entity
│       │       │   │   └── MemberRole.java             # enum: OWNER, MEMBER
│       │       │   └── dto/
│       │       │       └── MemberResponse.java
│       │       │   # NOTE: No controller here — membership is managed through
│       │       │   # recruitment (accept/invite) or rally management (remove member)
│       │       │
│       │       ├── workspace/
│       │       │   ├── controller/
│       │       │   │   ├── WorkspaceController.java    # /api/v1/rallies/{id}/workspace
│       │       │   │   └── ResourceController.java
│       │       │   ├── service/
│       │       │   │   ├── WorkspaceService.java
│       │       │   │   ├── ResourceService.java
│       │       │   │   └── ActivityService.java
│       │       │   ├── repository/
│       │       │   │   ├── ResourceRepository.java
│       │       │   │   └── ActivityRepository.java
│       │       │   └── domain/
│       │       │       ├── Resource.java               # @Entity — shared link/file reference
│       │       │       └── ActivityEvent.java          # @Entity — project activity log
│       │       │
│       │       ├── task/
│       │       │   ├── controller/
│       │       │   │   └── TaskController.java         # /api/v1/rallies/{id}/tasks
│       │       │   ├── service/
│       │       │   │   └── TaskService.java
│       │       │   ├── repository/
│       │       │   │   └── TaskRepository.java
│       │       │   └── domain/
│       │       │       ├── Task.java                   # @Entity
│       │       │       ├── TaskStatus.java             # enum: TODO, IN_PROGRESS, DONE
│       │       │       └── TaskPriority.java           # enum: LOW, MEDIUM, HIGH
│       │       │
│       │       ├── chat/
│       │       │   ├── controller/
│       │       │   │   ├── ChatRestController.java     # /api/v1/rallies/{id}/messages (history)
│       │       │   │   └── ChatWebSocketController.java # @MessageMapping STOMP handlers
│       │       │   ├── service/
│       │       │   │   └── MessageService.java
│       │       │   ├── repository/
│       │       │   │   └── MessageRepository.java
│       │       │   └── domain/
│       │       │       └── Message.java                # @Entity
│       │       │
│       │       ├── notification/
│       │       │   ├── controller/
│       │       │   │   └── NotificationController.java # /api/v1/notifications
│       │       │   ├── service/
│       │       │   │   ├── NotificationService.java    # Persist + deliver
│       │       │   │   └── RealtimePublisher.java      # Wraps SimpMessagingTemplate
│       │       │   ├── repository/
│       │       │   │   └── NotificationRepository.java
│       │       │   └── domain/
│       │       │       ├── Notification.java           # @Entity
│       │       │       └── NotificationType.java       # enum
│       │       │
│       │       └── meeting/                            # Phase 3+
│       │           ├── controller/
│       │           │   └── MeetingController.java      # /api/v1/rallies/{id}/meetings
│       │           ├── service/
│       │           │   ├── MeetingService.java
│       │           │   └── LiveKitTokenService.java
│       │           └── domain/
│       │               └── Meeting.java                # @Entity
│       │
│       └── resources/
│           ├── application.yml                         # Base config (no secrets)
│           ├── application-dev.yml                     # Dev overrides
│           ├── application-prod.yml                    # Prod overrides
│           └── db/
│               └── migration/                          # Flyway migrations
│                   ├── V1__create_users.sql
│                   ├── V2__create_profiles.sql
│                   ├── V3__create_rallies.sql
│                   ├── V4__create_membership.sql
│                   ├── V5__create_recruitment.sql
│                   ├── V6__create_tasks.sql
│                   ├── V7__create_chat.sql
│                   └── V8__create_notifications.sql
│
└── src/
    └── test/
        └── java/
            └── com/rally/
                ├── auth/
                │   ├── AuthServiceTest.java
                │   └── AuthControllerTest.java        # @WebMvcTest
                ├── recruitment/
                │   ├── ApplicationServiceTest.java
                │   └── ConcurrentApplicationTest.java # Testcontainers + threads
                ├── membership/
                │   └── MembershipServiceTest.java
                └── integration/
                    └── RallyIntegrationTest.java      # @SpringBootTest + Testcontainers
```

### Why package-by-feature, not package-by-layer?

Package-by-layer (`controller/`, `service/`, `repository/` at the top level) groups by technical role. This means to understand `Recruitment`, you must jump between three top-level folders. Package-by-feature means `recruitment/` contains its own controller, service, repository, and domain — the entire business capability is co-located. This maps directly to the domains in `plan.md` and enforces module thinking from day one.

---

## 6. Dependency Analysis

### Phase 1 — Required Immediately

| Dependency           | Artifact                                  | Why Rally Needs It                                              |
| -------------------- | ----------------------------------------- | --------------------------------------------------------------- |
| Spring Web           | `spring-boot-starter-web`                 | REST controllers, embedded Tomcat                               |
| Spring Security      | `spring-boot-starter-security`            | JWT auth, method security, CORS                                 |
| Spring Data JPA      | `spring-boot-starter-data-jpa`            | ORM, repositories, transactions                                 |
| PostgreSQL Driver    | `postgresql`                              | Connect to PostgreSQL                                           |
| Flyway               | `flyway-core`                             | Schema migrations — required from day one to avoid schema drift |
| Bean Validation      | `spring-boot-starter-validation`          | `@Valid`, `@NotBlank`, `@Size` on DTOs                          |
| Spring WebSocket     | `spring-boot-starter-websocket`           | STOMP broker, chat, notifications                               |
| jjwt (JJWT)          | `jjwt-api` + `jjwt-impl` + `jjwt-jackson` | JWT signing and parsing                                         |
| Spring Boot Actuator | `spring-boot-starter-actuator`            | `/actuator/health` for Docker healthchecks                      |
| Springdoc OpenAPI    | `springdoc-openapi-starter-webmvc-ui`     | API docs + Swagger UI during development                        |

### Phase 1 — Testing

| Dependency                  | Artifact                               | Why                                |
| --------------------------- | -------------------------------------- | ---------------------------------- |
| Spring Boot Test            | `spring-boot-starter-test`             | JUnit 5, Mockito, MockMvc          |
| Testcontainers (PostgreSQL) | `testcontainers` + `postgresql` module | Real database in integration tests |
| Spring Security Test        | `spring-security-test`                 | `@WithMockUser`, SecurityMockMvc   |

### Phase 3 — When Needed

| Dependency                       | Trigger                                                  |
| -------------------------------- | -------------------------------------------------------- |
| `spring-boot-starter-data-redis` | Multiple backend instances, or token revocation at scale |
| `spring-session-data-redis`      | Shared WebSocket presence across instances               |
| LiveKit Java SDK / HTTP client   | Meeting feature begins                                   |
| `spring-boot-starter-mail`       | Email notifications if implemented                       |

### Explicitly Not Adding

- **Spring Batch** — no batch processing in Rally.
- **Spring Cloud** — not microservices.
- **Netflix Eureka / Feign** — same reason.
- **Lombok** — deliberate. While convenient, it hides the structure of entities and DTOs from learners. Use IDE generation instead. This is proposed — open to discussion.
- **MapStruct** — also deferred. Explicit DTO mapping in a service layer is more readable when learning.

> [!IMPORTANT]
> The Lombok decision is a teaching trade-off. If the team decides the boilerplate is genuinely impeding progress, Lombok can be introduced. It is a decision to make explicitly, not by default.

---

## 7. Database Design

### 7.1 Entity Descriptions

| Entity            | Purpose                                                                |
| ----------------- | ---------------------------------------------------------------------- |
| `users`           | Authentication identity. Email, hashed password, account status.       |
| `user_profiles`   | Profile information. Display name, bio, skills, links. 1:1 with users. |
| `skills`          | Normalized skill catalog. Used by profiles and open roles.             |
| `profile_skills`  | M:N join — user's self-reported skills.                                |
| `rallies`         | A project/team. Owns project lifecycle + recruitment status.           |
| `open_roles`      | Required roles a rally is recruiting for. Many per rally.              |
| `role_skills`     | Skills required for an open role.                                      |
| `memberships`     | Active team membership. User + Rally + Role.                           |
| `applications`    | A user's request to join a rally. Tracks full lifecycle.               |
| `invitations`     | An owner's invitation to a user.                                       |
| `tasks`           | Work items in a rally. Status, priority, assignee, due date.           |
| `messages`        | Persistent chat messages in a rally's channel.                         |
| `notifications`   | Per-user, persistent event notifications.                              |
| `resources`       | Shared links or file references in a workspace.                        |
| `activity_events` | Audit log of significant events within a rally workspace.              |
| `meetings`        | Meeting session metadata. LiveKit room reference.                      |
| `refresh_tokens`  | Issued refresh tokens for token rotation/revocation.                   |

**Deliberately not creating separate tables for:**

- `roles` — `MemberRole` is an enum (`OWNER`, `MEMBER`). The complexity of a roles table is not justified at MVP.
- `task_comments` — Deferred from MVP. Can be added as a migration when needed.
- `read_receipts` per message — Too expensive at MVP. Use a per-channel `last_read_at` or simple unread count.

### 7.2 ER Diagram

```mermaid
erDiagram
    users ||--o| user_profiles : "has"
    users ||--o{ refresh_tokens : "has"
    users ||--o{ memberships : "joins via"
    users ||--o{ applications : "submits"
    users ||--o{ invitations : "receives"
    users ||--o{ notifications : "receives"
    users ||--o{ tasks : "assigned to"
    users ||--o{ messages : "sends"

    user_profiles ||--o{ profile_skills : "has"
    skills ||--o{ profile_skills : "tagged in"
    skills ||--o{ role_skills : "required for"

    rallies ||--o{ memberships : "has"
    rallies ||--o{ applications : "receives"
    rallies ||--o{ invitations : "sends"
    rallies ||--o{ tasks : "has"
    rallies ||--o{ messages : "has"
    rallies ||--o{ notifications : "generates"
    rallies ||--o{ resources : "has"
    rallies ||--o{ activity_events : "logs"
    rallies ||--o{ open_roles : "defines"
    rallies ||--o{ meetings : "hosts"

    open_roles ||--o{ role_skills : "requires"
    memberships }o--|| users : ""
    memberships }o--|| rallies : ""
```

### 7.3 Proposed Table Schema (DDL)

```sql
-- ============================================================
-- USERS & AUTH
-- ============================================================

CREATE TABLE users (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email       VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(72) NOT NULL,  -- bcrypt output
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_users_email ON users(email);

CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,  -- SHA-256 of the actual token
    issued_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked     BOOLEAN NOT NULL DEFAULT FALSE,
    revoked_at  TIMESTAMPTZ
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens(user_id);

-- ============================================================
-- PROFILES & SKILLS
-- ============================================================

CREATE TABLE user_profiles (
    user_id         UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    display_name    VARCHAR(80) NOT NULL,
    bio             TEXT,
    avatar_url      VARCHAR(2048),
    github_url      VARCHAR(2048),
    portfolio_url   VARCHAR(2048),
    availability    VARCHAR(30),  -- e.g. 'FULL_TIME', 'PART_TIME', 'WEEKENDS'
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE skills (
    id      SERIAL PRIMARY KEY,
    name    VARCHAR(80) NOT NULL UNIQUE,  -- normalized, lowercase
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE profile_skills (
    profile_user_id UUID NOT NULL REFERENCES user_profiles(user_id) ON DELETE CASCADE,
    skill_id        INT NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    PRIMARY KEY (profile_user_id, skill_id)
);

-- ============================================================
-- RALLIES
-- ============================================================

CREATE TABLE rallies (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id            UUID NOT NULL REFERENCES users(id),
    title               VARCHAR(120) NOT NULL,
    description         TEXT NOT NULL,
    category            VARCHAR(30) NOT NULL,  -- HACKATHON | ACADEMIC | STARTUP | OPEN_SOURCE
    status              VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
                        -- ACTIVE | COMPLETED | CANCELLED | ARCHIVED
    recruitment_status  VARCHAR(10) NOT NULL DEFAULT 'OPEN',
                        -- OPEN | CLOSED
    max_members         INT NOT NULL CHECK (max_members BETWEEN 2 AND 50),
    current_member_count INT NOT NULL DEFAULT 1 CHECK (current_member_count >= 0),
    recruitment_deadline TIMESTAMPTZ,
    project_deadline     TIMESTAMPTZ,
    is_public           BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_capacity CHECK (current_member_count <= max_members),
    CONSTRAINT chk_status_values CHECK (status IN ('ACTIVE','COMPLETED','CANCELLED','ARCHIVED')),
    CONSTRAINT chk_recruitment_values CHECK (recruitment_status IN ('OPEN','CLOSED'))
);

CREATE INDEX idx_rallies_status ON rallies(status);
CREATE INDEX idx_rallies_category ON rallies(category);
CREATE INDEX idx_rallies_recruitment ON rallies(recruitment_status);
CREATE INDEX idx_rallies_owner ON rallies(owner_id);
-- Full-text search index on title + description
CREATE INDEX idx_rallies_fts ON rallies USING GIN(
    to_tsvector('english', title || ' ' || description)
);

CREATE TABLE open_roles (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id    UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    title       VARCHAR(80) NOT NULL,
    description TEXT,
    slots       INT NOT NULL DEFAULT 1 CHECK (slots > 0),
    is_filled   BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE role_skills (
    role_id     UUID NOT NULL REFERENCES open_roles(id) ON DELETE CASCADE,
    skill_id    INT NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, skill_id)
);

-- ============================================================
-- MEMBERSHIP
-- ============================================================

CREATE TABLE memberships (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id    UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role        VARCHAR(10) NOT NULL DEFAULT 'MEMBER',  -- OWNER | MEMBER
    joined_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    left_at     TIMESTAMPTZ,  -- NULL = active
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,

    CONSTRAINT uq_active_membership UNIQUE (rally_id, user_id),
    CONSTRAINT chk_role_values CHECK (role IN ('OWNER', 'MEMBER'))
);

CREATE INDEX idx_memberships_rally ON memberships(rally_id) WHERE is_active = TRUE;
CREATE INDEX idx_memberships_user ON memberships(user_id) WHERE is_active = TRUE;

-- ============================================================
-- RECRUITMENT
-- ============================================================

CREATE TABLE applications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id        UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    applicant_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    open_role_id    UUID REFERENCES open_roles(id) ON DELETE SET NULL,
    message         TEXT,
    status          VARCHAR(10) NOT NULL DEFAULT 'PENDING',
                    -- PENDING | ACCEPTED | REJECTED | WITHDRAWN
    reviewed_by     UUID REFERENCES users(id),
    reviewed_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    -- One active application per user per rally
    CONSTRAINT uq_active_application UNIQUE (rally_id, applicant_id),
    CONSTRAINT chk_application_status CHECK (status IN ('PENDING','ACCEPTED','REJECTED','WITHDRAWN'))
);

CREATE INDEX idx_applications_rally ON applications(rally_id);
CREATE INDEX idx_applications_user ON applications(applicant_id);
CREATE INDEX idx_applications_pending ON applications(rally_id, status) WHERE status = 'PENDING';

CREATE TABLE invitations (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id        UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    invitee_id      UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    invited_by      UUID NOT NULL REFERENCES users(id),
    message         TEXT,
    status          VARCHAR(10) NOT NULL DEFAULT 'PENDING',
                    -- PENDING | ACCEPTED | DECLINED | EXPIRED
    expires_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_pending_invitation UNIQUE (rally_id, invitee_id),
    CONSTRAINT chk_invitation_status CHECK (status IN ('PENDING','ACCEPTED','DECLINED','EXPIRED'))
);

-- ============================================================
-- TASKS
-- ============================================================

CREATE TABLE tasks (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id    UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    status      VARCHAR(15) NOT NULL DEFAULT 'TODO',  -- TODO | IN_PROGRESS | DONE
    priority    VARCHAR(10) NOT NULL DEFAULT 'MEDIUM', -- LOW | MEDIUM | HIGH
    assignee_id UUID REFERENCES users(id) ON DELETE SET NULL,
    created_by  UUID NOT NULL REFERENCES users(id),
    due_date    TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT chk_task_status CHECK (status IN ('TODO','IN_PROGRESS','DONE')),
    CONSTRAINT chk_task_priority CHECK (priority IN ('LOW','MEDIUM','HIGH'))
);

CREATE INDEX idx_tasks_rally ON tasks(rally_id);
CREATE INDEX idx_tasks_assignee ON tasks(assignee_id);
CREATE INDEX idx_tasks_status ON tasks(rally_id, status);

-- ============================================================
-- CHAT
-- ============================================================

CREATE TABLE messages (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id    UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    sender_id   UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    content     TEXT NOT NULL CHECK (length(content) > 0 AND length(content) <= 4000),
    is_deleted  BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    edited_at   TIMESTAMPTZ
);

-- Range index for pagination (fetch messages before a cursor)
CREATE INDEX idx_messages_rally_time ON messages(rally_id, created_at DESC);

-- ============================================================
-- NOTIFICATIONS
-- ============================================================

CREATE TABLE notifications (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    rally_id        UUID REFERENCES rallies(id) ON DELETE SET NULL,  -- nullable
    type            VARCHAR(50) NOT NULL,
    title           VARCHAR(200) NOT NULL,
    body            TEXT,
    is_read         BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    read_at         TIMESTAMPTZ,
    metadata        JSONB  -- flexible: { "applicationId": "...", "taskId": "..." }
);

CREATE INDEX idx_notifications_recipient ON notifications(recipient_id, is_read, created_at DESC);

-- ============================================================
-- WORKSPACE — RESOURCES & ACTIVITY
-- ============================================================

CREATE TABLE resources (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id    UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    added_by    UUID NOT NULL REFERENCES users(id),
    title       VARCHAR(200) NOT NULL,
    url         VARCHAR(2048) NOT NULL,
    description TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_resources_rally ON resources(rally_id);

CREATE TABLE activity_events (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id    UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    actor_id    UUID REFERENCES users(id) ON DELETE SET NULL,
    event_type  VARCHAR(60) NOT NULL,  -- e.g. 'MEMBER_JOINED', 'TASK_COMPLETED'
    summary     TEXT NOT NULL,
    metadata    JSONB,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_activity_rally ON activity_events(rally_id, created_at DESC);

-- ============================================================
-- MEETINGS (Phase 3)
-- ============================================================

CREATE TABLE meetings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id        UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    created_by      UUID NOT NULL REFERENCES users(id),
    livekit_room    VARCHAR(120) NOT NULL UNIQUE,  -- LiveKit room name
    title           VARCHAR(120),
    started_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at        TIMESTAMPTZ,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_meetings_rally ON meetings(rally_id);
```

### 7.4 Deletion and Archival Strategy

| Entity           | Strategy                                     | Reason                                        |
| ---------------- | -------------------------------------------- | --------------------------------------------- |
| `users`          | Soft delete (`is_active = FALSE`)            | Preserves message history, membership records |
| `rallies`        | Status transition (`CANCELLED` / `ARCHIVED`) | Never hard-delete — referential integrity     |
| `memberships`    | Soft delete (`is_active = FALSE`, `left_at`) | Preserves history of participation            |
| `applications`   | Retain with final status                     | Audit trail for recruitment                   |
| `messages`       | Soft delete (`is_deleted = TRUE`)            | Preserve thread context; just blank content   |
| `tasks`          | Hard delete allowed                          | Low referential importance                    |
| `notifications`  | Hard delete after 90 days                    | Volume concern                                |
| `refresh_tokens` | Hard delete expired + revoked                | No value in retaining                         |

### 7.5 Transaction Boundaries

The critical transaction is **application acceptance**:

```
BEGIN;
  SELECT * FROM rallies WHERE id = ? FOR UPDATE;  -- Lock the rally row
  -- Verify: status = ACTIVE, recruitment_status = OPEN
  -- Verify: current_member_count < max_members
  -- Verify: application status = PENDING
  UPDATE applications SET status = 'ACCEPTED' WHERE id = ?;
  INSERT INTO memberships (rally_id, user_id, role) VALUES (?, ?, 'MEMBER');
  UPDATE rallies SET current_member_count = current_member_count + 1
    WHERE id = ?;
  -- If current_member_count = max_members: UPDATE recruitment_status = 'CLOSED'
COMMIT;
```

This is not `@Transactional` magic. It is a deliberately locked, ordered sequence.

---

## 8. Business Workflows and State Machines

### 8.1 Application Lifecycle

```mermaid
stateDiagram-v2
    [*] --> PENDING : User submits application
    PENDING --> ACCEPTED : Owner accepts
    PENDING --> REJECTED : Owner rejects
    PENDING --> WITHDRAWN : Applicant withdraws
    ACCEPTED --> [*] : Membership created
    REJECTED --> [*]
    WITHDRAWN --> [*]

    note right of PENDING
        Only one PENDING application
        per user per rally (DB constraint)
    end note
```

**Allowed transitions:**

| From     | To        | Actor     | Condition                                                    |
| -------- | --------- | --------- | ------------------------------------------------------------ |
| —        | PENDING   | Applicant | Rally is ACTIVE + recruitment OPEN + no existing application |
| PENDING  | ACCEPTED  | Owner     | Rally capacity not full + application still PENDING          |
| PENDING  | REJECTED  | Owner     | No conditions                                                |
| PENDING  | WITHDRAWN | Applicant | No conditions                                                |
| REJECTED | PENDING   | Applicant | Allowed (they may reapply after rejection)                   |

**Forbidden transitions:**

- Accepted → anything (membership already created; must use membership removal)
- WITHDRAWN → ACCEPTED/REJECTED (must resubmit)
- Any transition by non-owner/non-applicant

**Duplicate prevention:** `UNIQUE(rally_id, applicant_id)` on the `applications` table enforces one active application per user per rally at the database level. The application can be resubmitted after rejection or withdrawal by deleting/overwriting the row — or by keeping it and checking the status.

> [!IMPORTANT]
> **Decision required:** Should a rejected applicant be able to reapply? Option A: allow it (delete old rejected row, insert new one). Option B: reject immediately with "already applied" (keep the rejected row, block re-application). The plan doesn't specify this — needs approval.

### 8.2 Membership Lifecycle

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : Created via application acceptance or owner invite or owner at creation
    ACTIVE --> INACTIVE : Member leaves or is removed by owner
    INACTIVE --> [*]

    note right of ACTIVE
        OWNER membership cannot be removed
        without ownership transfer
    end note
```

**Rules:**

- One active membership per user per rally (DB unique constraint on `rally_id, user_id` where `is_active = TRUE`)
- Owner cannot leave without first transferring ownership or cancelling the rally
- Removing a member: set `is_active = FALSE`, `left_at = now()`. Decrement `current_member_count`.
- Access revocation: immediately after `is_active = FALSE`, all authorization checks will reject the user's requests to that rally's resources.

### 8.3 Rally Lifecycle

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : Created
    ACTIVE --> COMPLETED : Owner marks complete
    ACTIVE --> CANCELLED : Owner cancels
    COMPLETED --> ARCHIVED : Manual or scheduled
    CANCELLED --> ARCHIVED : Manual or scheduled

    note right of ACTIVE
        Workspace accessible in all states
        except ARCHIVED (read-only)
    end note
```

### 8.4 Recruitment Lifecycle (Independent)

```mermaid
stateDiagram-v2
    [*] --> OPEN : Rally created
    OPEN --> CLOSED : Capacity reached OR owner closes OR deadline passes
    CLOSED --> OPEN : Owner reopens (if capacity allows)

    note right of CLOSED
        Workspace remains fully accessible
        when recruitment is CLOSED
    end note
```

**Separation is critical:** `rally.status` and `rally.recruitment_status` are independent columns. A `COMPLETED` or `CANCELLED` rally always has `recruitment_status = CLOSED` — but a `CLOSED` recruitment does not mean the project is complete.

### 8.5 Team Capacity Enforcement

The race condition: Two owners (or concurrent requests) both try to accept the last available applicant at the same moment.

**Solution: `SELECT FOR UPDATE` on the rally row + application-level check inside the transaction.**

```sql
-- Pseudocode for acceptApplication(rallyId, applicationId)
BEGIN;
  -- Step 1: Lock the rally row exclusively
  SELECT id, current_member_count, max_members, status, recruitment_status
  FROM rallies
  WHERE id = :rallyId
  FOR UPDATE;

  -- Step 2: Validate state (at database read time, not before the lock)
  IF status != 'ACTIVE' OR recruitment_status != 'OPEN' THEN
    ROLLBACK; THROW ConflictException("Rally not accepting members");

  IF current_member_count >= max_members THEN
    ROLLBACK; THROW ConflictException("Team is full");

  -- Step 3: Lock and validate the application
  SELECT id, status FROM applications
  WHERE id = :applicationId AND rally_id = :rallyId
  FOR UPDATE;

  IF application.status != 'PENDING' THEN
    ROLLBACK; THROW ConflictException("Application no longer pending");

  -- Step 4: Accept
  UPDATE applications SET status = 'ACCEPTED', reviewed_at = now() WHERE id = :applicationId;
  INSERT INTO memberships (rally_id, user_id, role) VALUES (:rallyId, :userId, 'MEMBER');
  UPDATE rallies SET current_member_count = current_member_count + 1;

  -- Step 5: Auto-close if full
  IF new_count >= max_members THEN
    UPDATE rallies SET recruitment_status = 'CLOSED';

COMMIT;
```

One concurrent transaction will acquire the lock first. The second will wait, then see the now-full count and throw a `ConflictException` — not silently create an over-capacity membership.

**Why not optimistic locking (`@Version`)?** It would retry the transaction on conflict, but the retry would also fail (capacity is still full), and it generates extra round-trips. The `FOR UPDATE` lock is cleaner here: one transaction wins, the other gets a clear error.

---

## 9. API Design

### 9.1 Conventions

- Base path: `/api/v1`
- Resources: plural nouns (`/rallies`, `/users`, `/applications`)
- Nested resources for context: `/rallies/{rallyId}/tasks`
- Methods: `GET` (read), `POST` (create), `PUT` (replace), `PATCH` (partial update), `DELETE`
- All responses: `Content-Type: application/json`
- Auth: `Authorization: Bearer <access_token>` on protected endpoints
- Timestamps: ISO 8601 UTC (`2026-11-23T07:34:00Z`)
- IDs: UUID strings

### 9.2 Standard Error Response

```json
{
  "status": 404,
  "error": "NOT_FOUND",
  "message": "Rally with id 'abc' not found",
  "path": "/api/v1/rallies/abc",
  "timestamp": "2026-11-23T07:34:00Z"
}
```

Validation errors include a `violations` array:

```json
{
  "status": 400,
  "error": "VALIDATION_FAILED",
  "message": "Request validation failed",
  "violations": [
    { "field": "title", "message": "must not be blank" },
    { "field": "maxMembers", "message": "must be between 2 and 50" }
  ]
}
```

### 9.3 Pagination Envelope

```json
{
  "content": [...],
  "page": 0,
  "size": 20,
  "totalElements": 143,
  "totalPages": 8,
  "last": false
}
```

### 9.4 Endpoint List

#### Auth

| Method | Path                    | Description           | Auth                           |
| ------ | ----------------------- | --------------------- | ------------------------------ |
| `POST` | `/api/v1/auth/register` | Register new user     | Public                         |
| `POST` | `/api/v1/auth/login`    | Login, receive tokens | Public                         |
| `POST` | `/api/v1/auth/refresh`  | Refresh access token  | Public (refresh token in body) |
| `POST` | `/api/v1/auth/logout`   | Revoke refresh token  | Required                       |

#### Users & Profiles

| Method | Path                            | Description            | Auth     |
| ------ | ------------------------------- | ---------------------- | -------- |
| `GET`  | `/api/v1/users/{id}/profile`    | Get public profile     | Public   |
| `GET`  | `/api/v1/users/me/profile`      | Get own profile        | Required |
| `PUT`  | `/api/v1/users/me/profile`      | Update own profile     | Required |
| `GET`  | `/api/v1/users/me/rallies`      | My rallies (member of) | Required |
| `GET`  | `/api/v1/users/me/applications` | My applications        | Required |
| `GET`  | `/api/v1/skills`                | Skill catalog          | Public   |

#### Rally Management

| Method   | Path                                    | Description                           | Auth                      |
| -------- | --------------------------------------- | ------------------------------------- | ------------------------- |
| `GET`    | `/api/v1/rallies`                       | Discover rallies (search/filter/page) | Public                    |
| `POST`   | `/api/v1/rallies`                       | Create rally                          | Required                  |
| `GET`    | `/api/v1/rallies/{id}`                  | Get rally details                     | Public (members see more) |
| `PUT`    | `/api/v1/rallies/{id}`                  | Update rally                          | Owner                     |
| `PATCH`  | `/api/v1/rallies/{id}/status`           | Change project status                 | Owner                     |
| `PATCH`  | `/api/v1/rallies/{id}/recruitment`      | Open or close recruitment             | Owner                     |
| `GET`    | `/api/v1/rallies/{id}/members`          | List members                          | Member                    |
| `DELETE` | `/api/v1/rallies/{id}/members/{userId}` | Remove member                         | Owner                     |
| `POST`   | `/api/v1/rallies/{id}/leave`            | Leave rally                           | Active member             |

#### Recruitment

| Method   | Path                                               | Description                 | Auth               |
| -------- | -------------------------------------------------- | --------------------------- | ------------------ |
| `GET`    | `/api/v1/rallies/{id}/applications`                | List applications for rally | Owner              |
| `POST`   | `/api/v1/rallies/{id}/applications`                | Submit application          | Required           |
| `GET`    | `/api/v1/rallies/{id}/applications/{appId}`        | Get application detail      | Owner or Applicant |
| `PATCH`  | `/api/v1/rallies/{id}/applications/{appId}/accept` | Accept application          | Owner              |
| `PATCH`  | `/api/v1/rallies/{id}/applications/{appId}/reject` | Reject application          | Owner              |
| `DELETE` | `/api/v1/rallies/{id}/applications/{appId}`        | Withdraw application        | Applicant          |
| `POST`   | `/api/v1/rallies/{id}/invitations`                 | Send invitation             | Owner              |
| `PATCH`  | `/api/v1/invitations/{id}/accept`                  | Accept invitation           | Invitee            |
| `PATCH`  | `/api/v1/invitations/{id}/decline`                 | Decline invitation          | Invitee            |

#### Workspace

| Method   | Path                                          | Description        | Auth                  |
| -------- | --------------------------------------------- | ------------------ | --------------------- |
| `GET`    | `/api/v1/rallies/{id}/workspace`              | Workspace overview | Member                |
| `GET`    | `/api/v1/rallies/{id}/activity`               | Activity feed      | Member                |
| `GET`    | `/api/v1/rallies/{id}/resources`              | List resources     | Member                |
| `POST`   | `/api/v1/rallies/{id}/resources`              | Add resource       | Member                |
| `DELETE` | `/api/v1/rallies/{id}/resources/{resourceId}` | Delete resource    | Member (own) or Owner |

#### Tasks

| Method   | Path                                         | Description        | Auth             |
| -------- | -------------------------------------------- | ------------------ | ---------------- |
| `GET`    | `/api/v1/rallies/{id}/tasks`                 | List tasks         | Member           |
| `POST`   | `/api/v1/rallies/{id}/tasks`                 | Create task        | Member           |
| `GET`    | `/api/v1/rallies/{id}/tasks/{taskId}`        | Get task           | Member           |
| `PUT`    | `/api/v1/rallies/{id}/tasks/{taskId}`        | Update task        | Member           |
| `PATCH`  | `/api/v1/rallies/{id}/tasks/{taskId}/status` | Update task status | Member           |
| `DELETE` | `/api/v1/rallies/{id}/tasks/{taskId}`        | Delete task        | Owner or Creator |

#### Chat (REST — history only)

| Method   | Path                                        | Description                              | Auth           |
| -------- | ------------------------------------------- | ---------------------------------------- | -------------- |
| `GET`    | `/api/v1/rallies/{id}/messages`             | Fetch message history (cursor-paginated) | Member         |
| `DELETE` | `/api/v1/rallies/{id}/messages/{messageId}` | Delete own message                       | Message author |

#### Notifications

| Method  | Path                              | Description                    | Auth     |
| ------- | --------------------------------- | ------------------------------ | -------- |
| `GET`   | `/api/v1/notifications`           | List notifications (paginated) | Required |
| `PATCH` | `/api/v1/notifications/{id}/read` | Mark read                      | Required |
| `POST`  | `/api/v1/notifications/read-all`  | Mark all read                  | Required |

### 9.5 Key Request/Response Examples

**POST `/api/v1/rallies`**

```json
// Request
{
  "title": "AI Study Group — ML From Scratch",
  "description": "Building common ML algorithms from scratch to deeply understand them.",
  "category": "ACADEMIC",
  "maxMembers": 5,
  "recruitmentDeadline": "2027-01-15T00:00:00Z",
  "projectDeadline": "2027-04-30T00:00:00Z",
  "openRoles": [
    {
      "title": "ML Engineer",
      "slots": 2,
      "requiredSkillIds": [1, 7]
    }
  ]
}

// Response 201 Created
{
  "id": "550e8400-e29b-41d4-a716-446655440000",
  "title": "AI Study Group — ML From Scratch",
  "owner": { "id": "...", "displayName": "Yuvraj" },
  "category": "ACADEMIC",
  "status": "ACTIVE",
  "recruitmentStatus": "OPEN",
  "maxMembers": 5,
  "currentMemberCount": 1,
  "createdAt": "2026-11-23T07:34:00Z"
}
```

---

## 10. Security Architecture

### 10.1 Authentication Flow

**Registration → Login → Access Token → Refresh**

```mermaid
sequenceDiagram
    participant C as Client
    participant A as AuthController
    participant S as AuthService
    participant DB as PostgreSQL

    C->>A: POST /auth/register { email, password }
    A->>S: register(dto)
    S->>S: BCrypt.hash(password, 12)
    S->>DB: INSERT user + profile
    S-->>A: AuthResponse (access_token, refresh_token)
    A-->>C: 201 Created

    C->>A: POST /auth/login { email, password }
    A->>S: login(dto)
    S->>DB: SELECT user WHERE email = ?
    S->>S: BCrypt.verify(password, hash)
    S->>S: generateAccessToken(userId) — 15min JWT
    S->>S: generateRefreshToken() — opaque, 30 days
    S->>DB: INSERT refresh_tokens (hash of token, expires_at)
    S-->>A: AuthResponse
    A-->>C: 200 OK

    C->>A: POST /auth/refresh { refreshToken }
    A->>S: refresh(token)
    S->>DB: SELECT WHERE token_hash = SHA256(token) AND revoked = FALSE
    S->>S: Verify not expired
    S->>DB: UPDATE old token: revoked = TRUE (token rotation)
    S->>S: Issue new access + refresh tokens
    S->>DB: INSERT new refresh token
    S-->>C: New AuthResponse
```

### 10.2 JWT Design

- **Access token:** Short-lived (15 minutes). Signed with `HS256` or `RS256`. Contains: `sub` (userId), `iat`, `exp`, `roles`.
- **Refresh token:** Opaque random string (UUID or SecureRandom). Stored as SHA-256 hash in DB. 30-day expiry. Rotated on use.
- **No blacklist needed** for access tokens in Phase 1 — their 15-min TTL limits the exposure window. If you need immediate revocation (logout on all devices), that requires Redis or a DB blacklist — deferred to Phase 3.

> [!IMPORTANT]
> **Decision required:** `HS256` (symmetric, simpler) vs `RS256` (asymmetric, needed if other services will verify tokens). For a monolith, `HS256` is sufficient and simpler. Proposed: `HS256` for now.

### 10.3 Spring Security Configuration

```
SecurityFilterChain:
  - CorsFilter
  - JwtAuthenticationFilter (reads Bearer token, populates SecurityContext)
  - SessionManagementFilter (STATELESS)
  - AuthorizationFilter

Public paths:
  POST /api/v1/auth/**
  GET  /api/v1/rallies (discovery)
  GET  /api/v1/rallies/{id} (public view)
  GET  /api/v1/users/{id}/profile
  GET  /api/v1/skills
  GET  /actuator/health

All other paths: authenticated.
```

**Method-level authorization:**

```java
// Rally resource — owner only
@PreAuthorize("@rallyAuthz.isOwner(#rallyId, authentication)")
public RallyResponse updateRally(...) { ... }

// Workspace — member only
@PreAuthorize("@rallyAuthz.isMember(#rallyId, authentication)")
public WorkspaceResponse getWorkspace(...) { ... }
```

This keeps authorization logic in one place (the `RallyAuthorizationService` bean), not scattered across service methods.

### 10.4 WebSocket Security

- The WebSocket handshake is an HTTP upgrade — the JWT filter already runs on it.
- After the handshake, STOMP `CONNECT` frame carries the token in a header.
- A `ChannelInterceptor` validates the token and populates the `Principal` for the STOMP session.
- All `@MessageMapping` methods can call `SimpMessageHeaderAccessor.getUser()` to identify the sender.
- Subscriptions to `/topic/rally.{rallyId}.*` are validated against active membership in the rally.

### 10.5 Password Security

- **BCrypt** with cost factor 12. This is intentionally slow — that's the point.
- Never store plain text, never store MD5/SHA1 hashes.
- BCrypt output is 60 characters — `password_hash VARCHAR(72)` has headroom.

### 10.6 Rate Limiting

**Phase 1:** A simple in-memory rate limiter (Bucket4j) on:

- `POST /auth/login` — max 10 attempts/minute per IP
- `POST /auth/register` — max 5 registrations/minute per IP
- `POST /rallies/{id}/applications` — max 20/minute per user

**Phase 3:** Move to Redis-backed Bucket4j for persistence across restarts and multi-instance deployment.

### 10.7 Input Validation

- All DTOs annotated with Bean Validation (`@NotBlank`, `@Size`, `@Email`, `@Pattern`).
- Controllers use `@Valid` on `@RequestBody`.
- `GlobalExceptionHandler` catches `MethodArgumentNotValidException` and returns structured violations.
- SQL injection: JPA parameterized queries handle this. Never concatenate SQL strings.
- XSS: Content served as JSON (not HTML), so XSS risk is on the frontend. Backend validates content length.

### 10.8 Security Headers

Configured via Spring Security:

```
X-Content-Type-Options: nosniff
X-Frame-Options: DENY
Referrer-Policy: no-referrer
Content-Security-Policy: default-src 'self'
Strict-Transport-Security: max-age=31536000 (HTTPS only)
```

---

## 11. Realtime Architecture

### 11.1 Technology Decision: STOMP over WebSocket

Spring Boot's `spring-boot-starter-websocket` ships with a full STOMP implementation backed by an in-memory message broker. STOMP is a simple text protocol that maps well to pub/sub semantics Rally needs.

No external broker (RabbitMQ, Kafka) in Phase 1. The in-memory broker is sufficient for one server instance.

### 11.2 Topic Naming Convention

| Event            | Topic                             | Subscriber                    |
| ---------------- | --------------------------------- | ----------------------------- |
| Chat message     | `/topic/rally.{rallyId}.chat`     | All rally members             |
| Typing indicator | `/topic/rally.{rallyId}.typing`   | All rally members             |
| Presence update  | `/topic/rally.{rallyId}.presence` | All rally members             |
| Task update      | `/topic/rally.{rallyId}.tasks`    | All rally members             |
| Notification     | `/user/queue/notifications`       | Specific user (private queue) |

The `/user/queue/` prefix is STOMP's per-user channel — Spring routes it to only the connected user.

### 11.3 WebSocket Configuration

```
Endpoints:
  ws://host/ws  (SockJS fallback enabled for environments blocking raw WS)

Message broker:
  /topic  — broadcast (rally-wide events)
  /user   — unicast (per-user notifications)

App prefix:
  /app    — client sends to server handlers (@MessageMapping)

Client sends:
  /app/rally.{rallyId}.chat     — Send chat message
  /app/rally.{rallyId}.typing   — Typing indicator

Server pushes:
  /topic/rally.{rallyId}.chat     — Received by all subscribers
  /user/{userId}/queue/notifications — Received by one user
```

### 11.4 Persistent vs. Ephemeral Events

| Event            | Persist to DB?           | Reason                                 |
| ---------------- | ------------------------ | -------------------------------------- |
| Chat message     | ✅ Yes                   | History, reconnection recovery         |
| Notification     | ✅ Yes                   | User needs to see missed notifications |
| Task update      | ✅ Yes (via task entity) | State lives in DB                      |
| Typing indicator | ❌ No                    | Ephemeral, stale in milliseconds       |
| Presence         | ❌ No (Phase 1)          | In-memory per instance                 |
| Activity event   | ✅ Yes                   | Audit trail                            |

### 11.5 Reconnection and Missed Events

When a client reconnects:

1. Re-authenticate via REST (refresh token if needed).
2. Establish WebSocket connection with fresh token.
3. Fetch message history via `GET /api/v1/rallies/{id}/messages?before={timestamp}`.
4. Fetch unread notifications via `GET /api/v1/notifications?unread=true`.
5. Subscribe to topics — will receive real-time events going forward.

The client reconciles state from REST (the source of truth) + real-time events. This is simpler and more reliable than attempting to replay events over the WebSocket.

### 11.6 Redis's Role (Phase 3 Only)

When running multiple backend instances:

- The in-memory STOMP broker only knows about connections to its own instance.
- Redis Pub/Sub as a STOMP broker relay solves this: all instances subscribe to Redis; messages on one instance are broadcast to all.
- Spring's `enableStompBrokerRelay()` configuration handles this with a simple config change.

This is not needed in Phase 1 or 2 with a single instance.

---

## 12. Rally Meet Architecture (Phase 3+)

### 12.1 Why LiveKit

LiveKit is a managed WebRTC SFU (Selective Forwarding Unit). Building media transport from scratch is an entire separate engineering project. LiveKit Cloud handles:

- ICE/STUN/TURN negotiation.
- SFU routing (each participant receives only the streams they need).
- Recording.
- Screen sharing.

**Spring Boot's role:** Token generation, meeting lifecycle management, participant authorization. Spring Boot never touches media.

### 12.2 Meeting Lifecycle

```mermaid
sequenceDiagram
    participant M as Member
    participant API as Spring Boot
    participant DB as PostgreSQL
    participant LK as LiveKit Cloud

    M->>API: POST /api/v1/rallies/{id}/meetings
    API->>API: Verify M is active member
    API->>LK: Create room (room name = UUID)
    LK-->>API: Room created
    API->>DB: INSERT meeting (rally_id, livekit_room, created_by)
    API->>LK: Generate access token for M (room + identity)
    API-->>M: { meetingId, livekitToken, livekitUrl }

    M->>LK: Connect with token (direct, not through Spring Boot)
    LK-->>M: Media connection established

    Note over M,LK: Media flows directly between client and LiveKit
    Note over API: Spring Boot is not in the media path
```

### 12.3 Participant Authorization

When another member joins:

1. `POST /api/v1/meetings/{meetingId}/join`
2. Spring Boot verifies they are an active member of the rally.
3. Generates a LiveKit token scoped to that room + their identity.
4. Returns token to client.
5. Client connects directly to LiveKit.

A non-member cannot get a valid LiveKit token for the room — Spring Boot is the gatekeeper.

### 12.4 Cost Note

LiveKit Cloud pricing is based on participant-minutes. For a small team project with infrequent meetings, costs will be negligible. Self-hosted LiveKit is free but requires a server with good network. Recommend LiveKit Cloud initially.

---

## 13. Algorithms and Concurrency Considerations

### 13.1 Discovery and Search

**Problem:** Users need to find rallies by keyword, category, skill, status.

**Solution:** PostgreSQL full-text search + filtered queries.

```sql
SELECT r.* FROM rallies r
WHERE r.status = 'ACTIVE'
  AND r.recruitment_status = 'OPEN'
  AND r.category = :category  -- optional filter
  AND to_tsvector('english', r.title || ' ' || r.description)
      @@ plainto_tsquery('english', :searchQuery)  -- optional
  AND EXISTS (
    SELECT 1 FROM open_roles or2
    JOIN role_skills rs ON rs.role_id = or2.id
    WHERE or2.rally_id = r.id AND rs.skill_id = ANY(:skillIds)
  )
ORDER BY r.created_at DESC
LIMIT :size OFFSET :page * :size;
```

The GIN index on the FTS column makes this efficient. For MVP, this is sufficient. No Elasticsearch needed unless the data grows to hundreds of thousands of rows — which is unlikely at this stage.

**Complexity:** O(log N) with indexes. Edge case: empty search terms — default to `WHERE 1=1`, returning all matches by date.

### 13.2 Concurrent Application Acceptance

Covered in Section 7.5 and 8.5. The `SELECT FOR UPDATE` on the rally row serializes all concurrent acceptance attempts. The worst case is waiting a few milliseconds for the lock — entirely acceptable.

### 13.3 Duplicate Application Prevention

Two concurrent clicks of "Apply" from the same user. Solution: `UNIQUE(rally_id, applicant_id)` on `applications`. The second `INSERT` raises a `DataIntegrityViolationException`, which is caught and surfaced as a `409 Conflict` with a clear message.

### 13.4 Notification Generation

**Problem:** Multiple modules need to generate notifications (recruitment, membership, tasks).

**Solution:** A `NotificationService` with explicit methods, called by other services after their core operation.

```
ApplicationService.accept() calls:
  → notificationService.notifyApplicationAccepted(applicant, rally)
  → activityService.log(rally, "MEMBER_JOINED", ...)
```

No event bus needed in Phase 1. Direct service calls are simpler, more debuggable, and transaction-safe (the notification is created in the same transaction as the acceptance). An internal Spring `ApplicationEvent` can be introduced in Phase 2 if the notification logic becomes a maintenance burden.

### 13.5 Unread State

**Problem:** How to track unread notifications efficiently.

**Solution:** `is_read BOOLEAN` column on `notifications`. `GET /api/v1/notifications` returns unread items first. Count: `SELECT COUNT(*) WHERE recipient_id = ? AND is_read = FALSE`. This is fast with the index `(recipient_id, is_read, created_at DESC)`.

For chat unread: Store `last_read_at TIMESTAMPTZ` per user per rally (a simple join table or as a column on `memberships`). Count unread as `SELECT COUNT(*) FROM messages WHERE rally_id = ? AND created_at > :last_read_at`.

---

## 14. Testing Strategy

### 14.1 Layer Strategy

| Test Type   | Framework                          | What It Tests                        | Speed  |
| ----------- | ---------------------------------- | ------------------------------------ | ------ |
| Unit        | JUnit 5 + Mockito                  | Service logic, state machines, utils | Fast   |
| Controller  | MockMvc + `@WebMvcTest`            | HTTP binding, validation, auth       | Medium |
| Repository  | `@DataJpaTest` + Testcontainers    | Queries, constraints, indexes        | Medium |
| Integration | `@SpringBootTest` + Testcontainers | Full request lifecycle               | Slow   |
| Concurrency | Integration + threads              | Race conditions                      | Slow   |
| WebSocket   | `StompClient` in test              | STOMP message delivery               | Slow   |

### 14.2 Critical Invariants That Must Never Break

1. **A user cannot join a rally that is at capacity.** Test: fill to `max_members - 1`, then run N concurrent acceptance requests, verify exactly one succeeds.
2. **A user cannot have two active memberships in the same rally.**
3. **Non-members cannot access workspace, tasks, or chat.**
4. **A non-owner cannot accept applications.**
5. **Refresh token rotation: used token must be revoked before the new one is issued.**
6. **Withdrawn or rejected application cannot be accepted.**

### 14.3 Concurrency Test Example

```java
@Test
void concurrentAcceptance_onlyOneMembershipCreated() throws Exception {
    // Setup: rally with max 2 members, 1 existing member (the owner), 5 pending applications
    int threadCount = 5;
    ExecutorService pool = Executors.newFixedThreadPool(threadCount);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpStatus>> results = new ArrayList<>();

    for (Application app : pendingApplications) {
        results.add(pool.submit(() -> {
            start.await();
            return applicationService.accept(rally.getId(), app.getId(), owner.getId()).getStatus();
        }));
    }

    start.countDown(); // Release all threads simultaneously
    pool.shutdown();
    pool.awaitTermination(10, TimeUnit.SECONDS);

    long accepted = results.stream()
        .filter(f -> f.get() == HttpStatus.OK).count();
    long failed = results.stream()
        .filter(f -> f.get() == HttpStatus.CONFLICT).count();

    assertThat(accepted).isEqualTo(1); // Exactly one slot filled
    assertThat(failed).isEqualTo(4);
    assertThat(membershipRepository.countByRallyId(rally.getId())).isEqualTo(2); // owner + 1
}
```

### 14.4 Authorization Test Example

```java
@Test
@WithMockUser(username = "non-member-user-id")
void nonMember_cannotAccessWorkspace() throws Exception {
    mockMvc.perform(get("/api/v1/rallies/{id}/workspace", rally.getId()))
        .andExpect(status().isForbidden());
}

@Test
void unauthenticated_cannotAccessWorkspace() throws Exception {
    mockMvc.perform(get("/api/v1/rallies/{id}/workspace", rally.getId()))
        .andExpect(status().isUnauthorized());
}
```

---

## 15. Deployment Architecture

### 15.1 Initial Deployment (Phase 1–2)

```mermaid
flowchart LR
    subgraph Cloud["Cloud Platform (Render / Railway / Fly.io)"]
        BE["Spring Boot JAR\n(Docker container)"]
        DB[("PostgreSQL\n(Managed instance)")]
    end

    subgraph Frontend["Frontend Hosting"]
        FE["React (Vite)\nVercel / Cloudflare Pages"]
    end

    FE -- "HTTPS API calls" --> BE
    FE -- "WSS WebSocket" --> BE
    BE -- "JDBC" --> DB
```

**Recommended platform for initial deployment:** **Render.com**

- Free tier for PostgreSQL and web services.
- Supports Docker.
- WebSocket connections work without special configuration.
- Simple environment variable management.
- No Kubernetes, no VPCs, no IAM policies to configure.

**Frontend:** Vercel or Cloudflare Pages — zero-config, free tier, global CDN.

### 15.2 Docker

```
Dockerfile (backend):
  - Multi-stage build
  - Build stage: Maven + JDK 21
  - Runtime stage: JRE 21 (smaller image)
  - Exposes port 8080
  - Healthcheck: GET /actuator/health

docker-compose.yml (local development):
  - spring-boot service
  - postgres service (official image)
  - Volumes for postgres data persistence
```

### 15.3 Configuration and Secrets

- `application.yml` — non-sensitive defaults.
- `application-dev.yml` — dev database URL, debug logging.
- `application-prod.yml` — prod profile, `spring.datasource.url=${DATABASE_URL}`.
- **Secrets never in code.** All credentials in environment variables: `DATABASE_URL`, `JWT_SECRET`, `LIVEKIT_API_KEY`, etc.
- Render.com injects these as environment variables automatically.

### 15.4 CI/CD

**GitHub Actions:**

1. On pull request: run tests (Testcontainers needs Docker runner).
2. On merge to `main`: build Docker image, push to registry, deploy to Render.

### 15.5 Logging and Monitoring

- **Logging:** SLF4J + Logback (bundled with Spring Boot). JSON output in production via Logstash encoder.
- **Structured logs:** Include `userId`, `rallyId`, `requestId` in MDC for correlation.
- **Health checks:** `/actuator/health` endpoint. Render.com uses it for zero-downtime deploys.
- **Metrics:** Spring Boot Actuator exposes Micrometer metrics. Connect to Render.com dashboard or a free Grafana Cloud tier later.
- **Backups:** Render.com managed PostgreSQL includes automated daily backups.

---

## 16. Phased Implementation Roadmap

### Phase 0 — Foundation (Week 1)

**Objective:** A working Spring Boot application with database, security skeleton, and testing infrastructure.

**Scope:**

- Spring Boot project initialized (Spring Initializr).
- `application.yml` with dev/prod profiles.
- PostgreSQL connection configured.
- Flyway with first migration (`V1__create_users.sql`).
- `GlobalExceptionHandler` with standard error format.
- JWT filter skeleton (validate token, populate `SecurityContext`).
- `GET /actuator/health` returns `UP`.
- Docker Compose for local development.
- Testcontainers configured.
- One integration test that verifies the application starts and health endpoint responds.

**Acceptance criteria:**

- Application starts without errors.
- `/actuator/health` → `{"status":"UP"}`.
- Testcontainers integration test passes.
- Database migrations run on startup.

**Gate:** Must pass before Phase 1.

---

### Phase 1 — Auth and Profiles (Week 2)

**Objective:** Working registration, login, JWT auth, and user profiles.

**Scope:**

- `users` and `user_profiles` tables and migrations.
- `skills` table seeded with common skills.
- `AuthController`: register, login, refresh, logout.
- `ProfileController`: get profile, update own profile.
- JWT generation and validation.
- Refresh token storage and rotation.
- BCrypt password hashing.
- `JwtAuthenticationFilter` integrated into the filter chain.
- Input validation on all DTOs.
- Rate limiting on auth endpoints.

**Tests:**

- Unit: `AuthService`, `JwtService`.
- Controller: `AuthController`, `ProfileController` with MockMvc.
- Integration: register → login → access protected endpoint → refresh → logout.
- Security: expired token rejected, tampered token rejected.

**Acceptance criteria:**

- Full auth flow works end-to-end.
- Protected endpoints return `401` without token.
- Refresh token rotation: old token revoked after refresh.

---

### Phase 2 — Rally Management and Discovery (Week 3)

**Objective:** Create, view, search, and filter rallies.

**Scope:**

- `rallies`, `open_roles`, `role_skills` tables.
- `RallyController`: CRUD, status transitions.
- `DiscoveryController`: paginated search with filters.
- Full-text search with PostgreSQL GIN index.
- `memberships` table — owner membership created on rally creation.
- Public vs. member visibility distinction.

**Tests:**

- Discovery filter combinations.
- Status transition rules.
- Owner-only endpoints return `403` for non-owners.
- Pagination correctness.

---

### Phase 3 — Recruitment (Week 4–5)

**Objective:** Full application/invitation lifecycle with concurrent safety.

**Scope:**

- `applications` and `invitations` tables.
- `ApplicationService` with `SELECT FOR UPDATE` acceptance.
- `InvitationService`.
- Membership creation on acceptance.
- Auto-close recruitment when capacity reached.
- `NotificationService` basic implementation.
- Notifications for: application received, accepted, rejected.

**Tests:**

- **Concurrency test:** N simultaneous acceptance attempts for the last slot → exactly 1 succeeds.
- Duplicate application rejected.
- State transition rules enforced.
- Notification created on acceptance/rejection.

---

### Phase 4 — Workspace, Tasks, and Resources (Week 6)

**Objective:** Functional collaborative workspace for team members.

**Scope:**

- `tasks`, `resources`, `activity_events` tables.
- `TaskController`: CRUD, status update.
- `ResourceController`: add/remove shared links.
- `ActivityService`: auto-log significant events.
- Authorization: workspace is member-only.
- Task assignment notifications.

**Tests:**

- Non-member cannot access workspace endpoints.
- Task status transitions.
- Activity log entries created for key events.

---

### Phase 5 — Real-time Chat and Notifications (Week 7–8)

**Objective:** WebSocket chat, presence, typing indicators, and notification delivery.

**Scope:**

- `messages` table.
- WebSocket/STOMP configuration.
- `ChatWebSocketController` for inbound messages.
- `ChatRestController` for message history (cursor pagination).
- `RealtimePublisher` for notification push via `/user/queue/notifications`.
- Client subscription validation (membership check).
- Typing indicator events (ephemeral, not persisted).

**Tests:**

- WebSocket integration test: send message, verify delivery to all subscribers.
- Non-member subscription to rally topic rejected.
- Message history paginates correctly.
- Notification delivered via WebSocket on application events.

---

### Phase 6 — Hardening, Deployment, Real Users (Week 9–10)

**Objective:** Deployed, tested with real users.

**Scope:**

- Dockerfile + multi-stage build.
- GitHub Actions CI/CD pipeline.
- Deploy to Render.com (backend + PostgreSQL).
- Deploy frontend to Vercel.
- Environment variable management.
- Structured JSON logging.
- Security header configuration.
- End-to-end test of full user journey.
- Load test: discovery endpoint with 1000+ rallies.

---

### Phase 7 — Redis and Scaling (If Needed)

**Objective:** Introduce Redis only if a concrete problem requires it.

**Trigger conditions:**

- Multiple backend instances needed (horizontal scaling).
- Token revocation at scale becomes a concern.
- Presence tracking breaks with multi-instance.

**Scope:**

- Redis Pub/Sub for STOMP broker relay.
- Token revocation blacklist.
- Rate limiter persistence.

---

### Phase 8 — Rally Meet (After Phase 6)

**Objective:** In-platform video meetings.

**Scope:**

- LiveKit Cloud account + API keys.
- `meetings` table.
- `MeetingController`, `LiveKitTokenService`.
- Meeting lifecycle (create, join, end).
- Meeting history in workspace.

---

## 17. Risks, Tradeoffs, and Decisions Requiring Approval

### Decisions Already Proposed (Awaiting Approval)

| #   | Decision                      | Proposal                                            | Alternative                     | Impact                                                              |
| --- | ----------------------------- | --------------------------------------------------- | ------------------------------- | ------------------------------------------------------------------- |
| D1  | Redis timing                  | Defer to Phase 7                                    | Add in Phase 1                  | Lower initial complexity; risk if scaling needs arise earlier       |
| D2  | JWT algorithm                 | HS256 (symmetric)                                   | RS256 (asymmetric)              | HS256 simpler; RS256 needed only if external services verify tokens |
| D3  | Reapplication after rejection | Allow reapply (delete old rejected row, insert new) | Block reapplication permanently | Product experience decision; no technical objection to either       |
| D4  | Lombok                        | Exclude from project                                | Include from start              | Excludes reduces magic; inclusion reduces boilerplate               |
| D5  | MapStruct                     | Exclude; write explicit DTO mapping                 | Include                         | Same as D4 — explicit is clearer for learning                       |
| D6  | Task comments                 | Defer from MVP                                      | Include in MVP                  | Straightforward to add; not in original MVP list                    |

### Known Risks

| Risk                                      | Likelihood                | Impact                             | Mitigation                                                 |
| ----------------------------------------- | ------------------------- | ---------------------------------- | ---------------------------------------------------------- |
| Concurrent acceptance bug under real load | Low (single instance)     | High (data corruption)             | `SELECT FOR UPDATE` + integration concurrency test         |
| WebSocket auth gap                        | Medium                    | High (unauthorized access to chat) | ChannelInterceptor + membership check on subscription      |
| Refresh token theft                       | Low                       | High                               | HTTPS only; short-lived access tokens; rotation            |
| FTS performance at scale                  | Low (MVP scale)           | Medium                             | GIN index already in schema; Elasticsearch available later |
| LiveKit cost                              | Low (infrequent meetings) | Low                                | Monitor participant-minutes; Cloud pricing is usage-based  |

### Tradeoffs Accepted

| Tradeoff                            | What We Give Up                                  | What We Gain                                             |
| ----------------------------------- | ------------------------------------------------ | -------------------------------------------------------- |
| Modular monolith over microservices | Independent deployment, isolated failure domains | Shared transactions, simple deployment, one JVM to debug |
| PostgreSQL FTS over Elasticsearch   | Advanced relevance ranking, analytics            | Zero additional infrastructure, strong consistency       |
| In-memory STOMP broker over Redis   | Multi-instance WebSocket                         | Zero configuration, no extra service to operate          |
| HS256 JWT over RS256                | External token verification                      | Simpler key management                                   |
| Explicit DTO mapping over MapStruct | Less boilerplate                                 | Visible, debuggable, teachable mapping code              |

---

> [!NOTE]
> This proposal is a **design document, not a specification**. Every section is open for review, challenge, and revision before a single line of application code is written. The goal of this document is to give us a shared mental model — not to lock us into decisions we haven't examined together.
