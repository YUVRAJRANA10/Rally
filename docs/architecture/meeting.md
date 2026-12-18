# Phase 8 Architecture — Rally Meet (LiveKit)

**Status:** Approved & In Implementation  
**Decision D9:** LiveKit Cloud via environment variables (`LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`), with graceful unconfigured fallback when omitted locally.

---

## 1. Design Principles

1. **Spring Boot is the gatekeeper; LiveKit Cloud routes all media.**
   Spring Boot never handles WebRTC media streams. It verifies active Rally membership, enforces one active meeting per Rally, persists meeting lifecycle metadata in PostgreSQL, and mints short-lived (1 hour) room-scoped LiveKit JWT tokens.
2. **Modular monolith boundaries:**
   - `meeting → shared, membership, rally, profile, notification, workspace`
   - No cross-module `@Repository` or `@Entity` imports; cross-module calls use `@Service` interfaces (`MembershipService`, `RallyAuthorizationService`, `RallyService`, `ProfileService`, `NotificationService`, `ActivityService`).
   - Lock order when starting a meeting: `Rally` (`SELECT ... FOR UPDATE`) → `Meeting` partial unique index (`uq_one_active_meeting_per_rally`).
   - Lock order when ending a meeting: `Meeting` (`SELECT ... FOR UPDATE`).
3. **Environment-gated availability:**
   - If `LIVEKIT_URL`, `LIVEKIT_API_KEY`, or `LIVEKIT_API_SECRET` is blank, the backend boots normally, reports `livekitConfigured: false` in `GET /api/v1/rallies/{rallyId}/meetings`, preserves meeting history queries, and returns HTTP `503` (`MEETINGS_NOT_CONFIGURED`) for `/meetings` start/join/remove actions.
4. **Zero extra JVM SDK bloat:**
   - Access tokens and server-to-server Twirp administrative JWTs are minted directly with `jjwt` (HS256, already in `pom.xml`) and RoomService RPC calls (`CreateRoom`, `DeleteRoom`, `ListRooms`, `ListParticipants`, `RemoveParticipant`) use Java 17's standard `HttpClient` against `/twirp/livekit.RoomService/*`. This avoids Kotlin/OkHttp/gRPC/Protobuf transitive version conflicts and works identically with LiveKit Cloud and self-hosted LiveKit servers.
5. **Automatic empty-room cleanup (`V17`):**
   - LiveKit `CreateRoom` sets both `empty_timeout` and `departure_timeout` (`rally.livekit.empty-timeout-seconds`, default `60`s).
   - PostgreSQL `meetings.empty_since` tracks when a live room first has `0` participants; `MeetingAutoCloseScheduler` reconciles active meetings every 10s, `POST /api/v1/meetings/{meetingId}/presence-sync` lets clients trigger immediate reconciliation when joining/leaving, and `GET /rallies/{rallyId}/meetings` reconciles before responding.
   - If a participant rejoins before `autoCloseAt`, `empty_since` resets cleanly; otherwise the meeting auto-closes (`endedBy = null`), records a `MEETING_ENDED` activity event, deletes the LiveKit room best-effort, and broadcasts WebSocket `ENDED`.

---

## 2. Database Schema (`V16__create_meetings.sql`)

```sql
CREATE TABLE IF NOT EXISTS meetings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    rally_id        UUID NOT NULL REFERENCES rallies(id) ON DELETE CASCADE,
    created_by      UUID NOT NULL REFERENCES users(id),
    ended_by        UUID REFERENCES users(id),
    livekit_room    VARCHAR(120) NOT NULL UNIQUE,
    title           VARCHAR(120),
    started_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at        TIMESTAMPTZ,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX IF NOT EXISTS idx_meetings_rally
    ON meetings(rally_id, started_at DESC);

CREATE UNIQUE INDEX IF NOT EXISTS uq_one_active_meeting_per_rally
    ON meetings(rally_id)
    WHERE is_active = TRUE;
```

The partial unique index guarantees at most **one active meeting per Rally** at a time, even under concurrent start requests.

---

## 3. REST & WebSocket Contract

All meeting endpoints require authentication and active Rally membership.

| Method | Path | Purpose | Who |
|---|---|---|---|
| `GET` | `/api/v1/rallies/{rallyId}/meetings` | Active meeting, live LiveKit participants, config flag, and meeting history | Active members |
| `POST` | `/api/v1/rallies/{rallyId}/meetings` | Start a new meeting, create LiveKit room, notify members, return join token | Active members |
| `POST` | `/api/v1/meetings/{meetingId}/join` | Validate active membership & active meeting, mint fresh 1-hour LiveKit token | Active members |
| `POST` | `/api/v1/meetings/{meetingId}/end` | End active meeting, close LiveKit room, record `MEETING_ENDED` activity | Creator or Rally owner |
| `POST` | `/api/v1/meetings/{meetingId}/presence-sync` | Sync LiveKit room presence/empty state and close expired empty meetings | Active members |
| `POST` | `/api/v1/meetings/{meetingId}/participants/{userId}/remove` | Disconnect a participant from the live LiveKit room | Creator or Rally owner |

### Realtime Topics & Notifications
- **WebSocket topic:** `/topic/rally.{rallyId}.meetings` (authorized in `StompAuthChannelInterceptor` for active members) broadcasts post-commit `STARTED` / `UPDATED` / `ENDED` events so workspace tabs refresh countdowns and live state immediately.
- **Notifications & Activity:** Starting a meeting writes a `MEETING_STARTED` workspace activity event and sends persistent `MEETING_STARTED` notifications to all other active Rally members. Ending a meeting writes a `MEETING_ENDED` activity event.
