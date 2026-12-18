import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Client } from '@stomp/stompjs';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Clock, Headphones, Mic, PhoneOff, Video } from 'lucide-react';
import { Link } from 'react-router';
import { API_BASE_URL, refreshSessionCookies } from '../api/client';
import {
  endRallyMeeting,
  fetchRallyMeetings,
  joinRallyMeeting,
  startRallyMeeting,
} from '../api/endpoints';
import type { JoinMeetingResponse, MeetingStatusEvent } from '../api/types';
import { EmptyState, ErrorBanner } from '../components/Feedback';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { useWorkspaceOverview } from '../layouts/WorkspaceLayout';
import { useMeetingSession } from '../meeting/MeetingSessionContext';
import { MEETING_TOPIC_PRESETS, formatDateTimeShort } from '../utils/formatters';
import { buildStompWebSocketUrl } from '../utils/websocket';

function formatDuration(startedAt: string, endedAt: string | null): string {
  const start = new Date(startedAt).getTime();
  const end = endedAt ? new Date(endedAt).getTime() : Date.now();
  if (Number.isNaN(start) || Number.isNaN(end) || end <= start) {
    return '< 1 min';
  }
  const totalMinutes = Math.round((end - start) / 60000);
  if (totalMinutes < 1) return '< 1 min';
  if (totalMinutes < 60) return `${totalMinutes} min`;
  const hours = Math.floor(totalMinutes / 60);
  const mins = totalMinutes % 60;
  return mins === 0 ? `${hours} hr` : `${hours} hr ${mins} min`;
}

export function WorkspaceMeetingsPage() {
  const { overview } = useWorkspaceOverview();
  const queryClient = useQueryClient();
  const { rally } = overview;
  const {
    activeCall,
    callNotice,
    clearCallNotice,
    setStageTarget,
    startOrJoinCall,
    leaveCall,
  } = useMeetingSession();

  const [meetingTitle, setMeetingTitle] = useState('');
  const [audioOnlyPref, setAudioOnlyPref] = useState(false);
  const [micOnPref, setMicOnPref] = useState(true);
  const [cameraOnPref, setCameraOnPref] = useState(false);

  const [localNotice, setLocalNotice] = useState<string | null>(null);
  const [confirmEndLobby, setConfirmEndLobby] = useState(false);
  const [pendingSwitchAction, setPendingSwitchAction] = useState<
    { kind: 'start' } | { kind: 'join'; meetingId: string } | null
  >(null);
  const [stageSlotEl, setStageSlotEl] = useState<HTMLDivElement | null>(null);

  const isInThisRallyCall = activeCall?.rallyId === rally.id;
  const isInOtherRallyCall = Boolean(activeCall && activeCall.rallyId !== rally.id);

  // Register portal target cleanly while viewing this Rally's Meetings tab in an active call.
  useEffect(() => {
    if (isInThisRallyCall && stageSlotEl) {
      setStageTarget(stageSlotEl);
      return () => setStageTarget(null);
    }
    setStageTarget(null);
    return undefined;
  }, [isInThisRallyCall, stageSlotEl, setStageTarget]);

  const meetingsQuery = useQuery({
    queryKey: ['workspace-meetings', rally.id],
    queryFn: ({ signal }) => fetchRallyMeetings(rally.id, signal),
    refetchInterval: (query) =>
      query.state.data?.activeMeeting && !isInThisRallyCall ? 10_000 : false,
  });

  useEffect(() => {
    let active = true;
    const client = new Client({
      brokerURL: buildStompWebSocketUrl(API_BASE_URL),
      reconnectDelay: 5000,
      heartbeatIncoming: 15000,
      heartbeatOutgoing: 15000,
      beforeConnect: async () => {
        try {
          await refreshSessionCookies();
        } catch {
          // Session refresh will retry or surface via REST errors
        }
      },
      onConnect: () => {
        if (!active) return;
        client.subscribe(`/topic/rally.${rally.id}.meetings`, (frame) => {
          if (!active) return;
          try {
            const event = JSON.parse(frame.body) as MeetingStatusEvent;
            queryClient.invalidateQueries({ queryKey: ['workspace-meetings', rally.id] });
            queryClient.invalidateQueries({ queryKey: ['workspace-overview', rally.id] });
            if (event.eventType === 'ENDED' && !isInThisRallyCall) {
              setLocalNotice(
                event.meeting.endedBy == null
                  ? 'The meeting closed automatically because no one was in the call.'
                  : 'The active meeting was ended.'
              );
            }
          } catch {
            // Ignore malformed frame
          }
        });
      },
    });
    client.activate();

    return () => {
      active = false;
      void client.deactivate();
    };
  }, [rally.id, isInThisRallyCall, queryClient]);

  const invalidateMeetingQueries = () => {
    queryClient.invalidateQueries({ queryKey: ['workspace-meetings', rally.id] });
    queryClient.invalidateQueries({ queryKey: ['workspace-overview', rally.id] });
  };

  const enterCall = (joined: JoinMeetingResponse) => {
    startOrJoinCall({
      rallyId: rally.id,
      rallyTitle: rally.title,
      joinData: joined,
      audioOnly: audioOnlyPref,
      initialMicOn: micOnPref,
      initialCameraOn: audioOnlyPref ? false : cameraOnPref,
    });
    invalidateMeetingQueries();
  };

  const startMutation = useMutation({
    mutationFn: () =>
      startRallyMeeting(rally.id, {
        title: meetingTitle.trim() ? meetingTitle.trim() : null,
      }),
    onMutate: () => {
      setLocalNotice(null);
      clearCallNotice();
    },
    onSuccess: (joined) => {
      setMeetingTitle('');
      setPendingSwitchAction(null);
      enterCall(joined);
    },
  });

  const joinMutation = useMutation({
    mutationFn: (meetingId: string) => joinRallyMeeting(meetingId),
    onMutate: () => {
      setLocalNotice(null);
      clearCallNotice();
    },
    onSuccess: (joined) => {
      setPendingSwitchAction(null);
      enterCall(joined);
    },
  });

  const endMutation = useMutation({
    mutationFn: (meetingId: string) => endRallyMeeting(meetingId),
    onSuccess: () => {
      setConfirmEndLobby(false);
      setLocalNotice('Meeting ended.');
      invalidateMeetingQueries();
    },
  });

  const handleStartSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (isInOtherRallyCall) {
      setPendingSwitchAction({ kind: 'start' });
      return;
    }
    startMutation.mutate();
  };

  const handleJoinClick = (meetingId: string) => {
    if (isInOtherRallyCall) {
      setPendingSwitchAction({ kind: 'join', meetingId });
      return;
    }
    joinMutation.mutate(meetingId);
  };

  const handleConfirmSwitchCall = () => {
    if (!pendingSwitchAction) return;
    leaveCall();
    if (pendingSwitchAction.kind === 'start') {
      startMutation.mutate();
    } else {
      joinMutation.mutate(pendingSwitchAction.meetingId);
    }
  };

  const data = meetingsQuery.data;
  const activeMeeting = data?.activeMeeting ?? null;
  const livekitConfigured = data?.livekitConfigured ?? false;
  const history = data?.history ?? [];
  const liveParticipants = data?.liveParticipants ?? [];
  const isReadOnlyRally = rally.status === 'CANCELLED' || rally.status === 'ARCHIVED';
  const mutationError = startMutation.error || joinMutation.error || endMutation.error;
  const visibleNotice = localNotice ?? callNotice;

  const autoCloseMs =
    !isInThisRallyCall && activeMeeting?.autoCloseAt && liveParticipants.length === 0
      ? Date.parse(activeMeeting.autoCloseAt)
      : NaN;
  const [countdownNowMs, setCountdownNowMs] = useState(() => Date.now());
  const countdownRefetchedForRef = useRef<string | null>(null);

  useEffect(() => {
    if (Number.isNaN(autoCloseMs)) {
      countdownRefetchedForRef.current = null;
      return;
    }
    setCountdownNowMs(Date.now());
    const timer = window.setInterval(() => {
      setCountdownNowMs(Date.now());
    }, 1000);
    return () => window.clearInterval(timer);
  }, [autoCloseMs, activeMeeting?.id]);

  const emptySecondsRemaining = !Number.isNaN(autoCloseMs)
    ? Math.max(0, Math.ceil((autoCloseMs - countdownNowMs) / 1000))
    : null;

  useEffect(() => {
    if (
      activeMeeting &&
      emptySecondsRemaining === 0 &&
      countdownRefetchedForRef.current !== activeMeeting.id
    ) {
      countdownRefetchedForRef.current = activeMeeting.id;
      void meetingsQuery.refetch();
      queryClient.invalidateQueries({ queryKey: ['workspace-overview', rally.id] });
    }
  }, [activeMeeting, emptySecondsRemaining, meetingsQuery, queryClient, rally.id]);

  if (meetingsQuery.isPending) {
    return (
      <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }} aria-label="Loading meetings">
        <div className="card">
          <div className="skeleton" style={{ width: '40%', height: 26 }} />
          <div className="skeleton" style={{ width: '100%', height: 96 }} />
        </div>
      </div>
    );
  }

  if (meetingsQuery.isError) {
    return (
      <ErrorBanner
        title="Could not load Meetings"
        message={meetingsQuery.error.message}
        onRetry={() => meetingsQuery.refetch()}
      />
    );
  }

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 20, paddingBottom: 56 }}>
      {visibleNotice && (
        <div className="alert alert-info" role="status">
          <span>{visibleNotice}</span>
          <button
            type="button"
            className="btn-text"
            onClick={() => {
              setLocalNotice(null);
              clearCallNotice();
            }}
          >
            Dismiss
          </button>
        </div>
      )}

      {mutationError && (
        <ErrorBanner title="Meeting action failed" message={mutationError.message} />
      )}

      {!livekitConfigured && (
        <div className="alert alert-info" role="status">
          <div>
            <strong>Live audio & video meetings are not enabled on this server yet</strong>
            <div style={{ marginTop: 4, fontSize: 13.5 }}>
              Voice and video calls are currently unavailable on this workspace. You can continue
              collaborating in Team Chat and Tasks.
            </div>
          </div>
        </div>
      )}

      {isInOtherRallyCall && activeCall && !pendingSwitchAction && (
        <div className="alert alert-info" role="status">
          <span>
            You are currently in a call in <strong>{activeCall.rallyTitle}</strong>. Starting or
            joining here will ask before switching calls.
          </span>
          <Link
            to={`/rallies/${activeCall.rallyId}/workspace/meetings`}
            className="btn btn-secondary btn-sm"
          >
            Return to {activeCall.rallyTitle} Call
          </Link>
        </div>
      )}

      {pendingSwitchAction && activeCall && (
        <div className="confirm-box" role="alert">
          <span className="confirm-text">
            You are currently connected to <strong>{activeCall.rallyTitle}</strong>. Leave that call
            and join <strong>{rally.title}</strong> instead?
          </span>
          <div style={{ display: 'flex', gap: 8 }}>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => setPendingSwitchAction(null)}
            >
              Stay in {activeCall.rallyTitle}
            </button>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              disabled={startMutation.isPending || joinMutation.isPending}
              onClick={handleConfirmSwitchCall}
            >
              Leave & Switch Call
            </button>
          </div>
        </div>
      )}

      {isInThisRallyCall && <div ref={setStageSlotEl} data-testid="rally-meeting-stage-slot" />}

      {!isInThisRallyCall && activeMeeting && (
        <section className="card" aria-label="Ongoing team meeting">
          <div className="card-head">
            <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
              <span className="chip chip-success">Live now</span>
              <h2 className="section-h2">{activeMeeting.title || 'Team Sync'}</h2>
            </div>
            <span className="mono-meta">Started {formatDateTimeShort(activeMeeting.startedAt)}</span>
          </div>

          <p className="field-hint">
            Started by{' '}
            <BuilderIdentityLink
              userId={activeMeeting.createdBy}
              displayName={activeMeeting.createdByDisplayName}
              username={activeMeeting.createdByUsername}
            />
            {liveParticipants.length > 0 &&
              ` · ${liveParticipants.length} builder${liveParticipants.length === 1 ? '' : 's'} currently connected`}
          </p>

          {emptySecondsRemaining !== null && (
            <div className="alert alert-info" role="status">
              <span>
                {emptySecondsRemaining > 0
                  ? `No one is in the call right now · Closing automatically in ${emptySecondsRemaining}s unless someone joins.`
                  : 'No one in the call · Closing empty meeting now...'}
              </span>
            </div>
          )}

          {liveParticipants.length > 0 && (
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              {liveParticipants.map((p) => {
                const memberAvatar = overview.members.find((m) => m.userId === p.identity)?.avatarUrl;
                return (
                  <span
                    key={p.identity}
                    className="chip chip-neutral"
                    style={{ display: 'inline-flex', alignItems: 'center', gap: 6, padding: '4px 10px 4px 5px' }}
                  >
                    <BuilderAvatar displayName={p.name} avatarUrl={memberAvatar} size="sm" />
                    <span>{p.name}</span>
                  </span>
                );
              })}
            </div>
          )}

          <div className="meet-pref-row">
            <label className="meet-pref-check">
              <input
                type="checkbox"
                checked={micOnPref}
                onChange={(e) => setMicOnPref(e.target.checked)}
              />
              <Mic size={14} aria-hidden="true" />
              <span>Join with microphone</span>
            </label>
            <label className="meet-pref-check">
              <input
                type="checkbox"
                checked={audioOnlyPref}
                onChange={(e) => {
                  const next = e.target.checked;
                  setAudioOnlyPref(next);
                  if (next) setCameraOnPref(false);
                }}
              />
              <Headphones size={14} aria-hidden="true" />
              <span>Audio-only mode</span>
            </label>
            {!audioOnlyPref && (
              <label className="meet-pref-check">
                <input
                  type="checkbox"
                  checked={cameraOnPref}
                  onChange={(e) => setCameraOnPref(e.target.checked)}
                />
                <Video size={14} aria-hidden="true" />
                <span>Start with camera on</span>
              </label>
            )}
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
            <button
              type="button"
              className="btn btn-primary"
              disabled={!livekitConfigured || joinMutation.isPending}
              onClick={() => handleJoinClick(activeMeeting.id)}
            >
              <Video size={16} aria-hidden="true" />
              <span>{joinMutation.isPending ? 'Connecting...' : 'Join Meeting'}</span>
            </button>

            {activeMeeting.canManage && !confirmEndLobby && (
              <button
                type="button"
                className="btn btn-secondary"
                style={{ color: 'var(--destructive)', borderColor: 'var(--destructive-border)' }}
                disabled={endMutation.isPending}
                onClick={() => setConfirmEndLobby(true)}
              >
                <PhoneOff size={15} aria-hidden="true" />
                <span>End Meeting</span>
              </button>
            )}
          </div>

          {confirmEndLobby && (
            <div className="confirm-box" role="alert">
              <span className="confirm-text">End this active meeting for everyone?</span>
              <div style={{ display: 'flex', gap: 8 }}>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={endMutation.isPending}
                  onClick={() => setConfirmEndLobby(false)}
                >
                  Cancel
                </button>
                <button
                  type="button"
                  className="btn btn-destructive btn-sm"
                  disabled={endMutation.isPending}
                  onClick={() => endMutation.mutate(activeMeeting.id)}
                >
                  {endMutation.isPending ? 'Ending...' : 'Confirm End'}
                </button>
              </div>
            </div>
          )}
        </section>
      )}

      {!isInThisRallyCall && !activeMeeting && (
        <section className="card" aria-label="Start a team meeting">
          <div className="card-head">
            <h2 className="section-h2">Start a Team Meeting</h2>
            <span className="mono-meta">HD AUDIO &amp; VIDEO · STAYS ACTIVE ACROSS TABS</span>
          </div>

          {isReadOnlyRally ? (
            <p className="field-hint">
              Meetings cannot be started because this Rally is {rally.status.toLowerCase()}.
            </p>
          ) : (
            <form onSubmit={handleStartSubmit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
              <div className="field">
                <label className="field-label" htmlFor="meeting-title">
                  Meeting topic (optional)
                </label>
                <div className="preset-chips-row" aria-label="Quick topic suggestions">
                  {MEETING_TOPIC_PRESETS.map((preset) => (
                    <button
                      key={preset}
                      type="button"
                      className={`preset-chip-btn${meetingTitle.trim() === preset ? ' is-selected' : ''}`}
                      onClick={() => setMeetingTitle(preset)}
                    >
                      {preset}
                    </button>
                  ))}
                </div>
                <input
                  id="meeting-title"
                  type="text"
                  className="control"
                  maxLength={120}
                  placeholder="Pick a quick topic above or enter any custom meeting topic"
                  value={meetingTitle}
                  onChange={(e) => setMeetingTitle(e.target.value)}
                />
              </div>

              <div className="meet-pref-row">
                <label className="meet-pref-check">
                  <input
                    type="checkbox"
                    checked={micOnPref}
                    onChange={(e) => setMicOnPref(e.target.checked)}
                  />
                  <Mic size={14} aria-hidden="true" />
                  <span>Join with microphone</span>
                </label>
                <label className="meet-pref-check">
                  <input
                    type="checkbox"
                    checked={audioOnlyPref}
                    onChange={(e) => {
                      const next = e.target.checked;
                      setAudioOnlyPref(next);
                      if (next) setCameraOnPref(false);
                    }}
                  />
                  <Headphones size={14} aria-hidden="true" />
                  <span>Audio-only mode</span>
                </label>
                {!audioOnlyPref && (
                  <label className="meet-pref-check">
                    <input
                      type="checkbox"
                      checked={cameraOnPref}
                      onChange={(e) => setCameraOnPref(e.target.checked)}
                    />
                    <Video size={14} aria-hidden="true" />
                    <span>Start with camera on</span>
                  </label>
                )}
              </div>

              <div>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={!livekitConfigured || startMutation.isPending}
                >
                  <Video size={16} aria-hidden="true" />
                  <span>{startMutation.isPending ? 'Starting Meeting...' : 'Start Meeting'}</span>
                </button>
              </div>
            </form>
          )}
        </section>
      )}

      <section className="card" aria-label="Meeting history">
        <div className="card-head">
          <h2 className="section-h2">Meeting History</h2>
          <span className="mono-meta">
            {history.length} SESSION{history.length === 1 ? '' : 'S'}
          </span>
        </div>

        {history.length === 0 ? (
          <EmptyState
            title="No meetings recorded yet"
            description="Past and live meetings started inside this workspace will appear here."
          />
        ) : (
          <div className="member-list">
            {history.map((item) => (
              <div key={item.id} className="member-row">
                <div style={{ minWidth: 0 }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                    <strong style={{ overflowWrap: 'anywhere' }}>{item.title || 'Team Sync'}</strong>
                    <span className={`chip ${item.isActive ? 'chip-success' : 'chip-neutral'}`}>
                      {item.isActive ? 'Live' : 'Ended'}
                    </span>
                  </div>
                  <div className="field-hint" style={{ marginTop: 4 }}>
                    Started by{' '}
                    <BuilderIdentityLink
                      userId={item.createdBy}
                      displayName={item.createdByDisplayName}
                      username={item.createdByUsername}
                    />{' '}
                    · {formatDateTimeShort(item.startedAt)}
                    {item.endedAt &&
                      ` · Ended ${formatDateTimeShort(item.endedAt)}${!item.endedBy ? ' (auto-closed)' : ''}`}
                  </div>
                </div>

                <div
                  className="mono-meta"
                  style={{ display: 'inline-flex', alignItems: 'center', gap: 5, flexShrink: 0 }}
                >
                  <Clock size={13} aria-hidden="true" />
                  <span>{formatDuration(item.startedAt, item.endedAt)}</span>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
