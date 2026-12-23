import {
  Component,
  useCallback,
  useEffect,
  useRef,
  useState,
  type KeyboardEvent,
  type PointerEvent as ReactPointerEvent,
  type ReactNode,
} from 'react';
import {
  CarouselLayout,
  ControlBar,
  FocusLayout,
  FocusLayoutContainer,
  GridLayout,
  LayoutContextProvider,
  LiveKitRoom,
  ParticipantTile,
  RoomAudioRenderer,
  useConnectionState,
  useLocalParticipant,
  useMaybeLayoutContext,
  useParticipants,
  usePinnedTracks,
  useRoomContext,
  useTracks,
} from '@livekit/components-react';
import {
  isEqualTrackRef,
  isTrackReference,
} from '@livekit/components-core';
import '@livekit/components-styles';
import { ConnectionState, DisconnectReason, Track } from 'livekit-client';
import {
  ArrowUpRight,
  Columns2,
  Compass,
  FolderKanban,
  GripHorizontal,
  Headphones,
  ListChecks,
  Maximize2,
  MessageSquare,
  Mic,
  MicOff,
  PhoneOff,
  ShieldAlert,
  Users,
  Video,
  VideoOff,
  Minimize2,
} from 'lucide-react';
import { Link, useInRouterContext } from 'react-router';
import type { JoinMeetingResponse } from '../api/types';
import { BuilderAvatar } from './BuilderAvatar';

export function disconnectReasonMessage(reason?: DisconnectReason): string | undefined {
  if (reason === DisconnectReason.PARTICIPANT_REMOVED) {
    return 'You were removed from the meeting by the host or rally owner.';
  }
  if (reason === DisconnectReason.ROOM_DELETED) {
    return 'The meeting was ended for all participants.';
  }
  if (reason === DisconnectReason.DUPLICATE_IDENTITY) {
    return 'Disconnected because you joined this meeting from another tab or device.';
  }
  return undefined;
}

export interface LiveKitStageProps {
  joinData: JoinMeetingResponse;
  rallyTitle: string;
  audioOnlyMode: boolean;
  onToggleAudioOnly: () => void;
  currentUserId: string;
  participantAvatars?: Record<string, string | null | undefined>;
  isEnding: boolean;
  onEndMeeting: () => Promise<void>;
  onRemoveParticipant: (userId: string) => Promise<void>;
  errorNotice: string | null;
  onClearError: () => void;
}

/**
 * Shared LiveKit room stage rendered inside an active <LiveKitRoom> + <LayoutContextProvider>.
 * Rendered via portal when viewing the Rally's Meetings tab without dropping connection on tab switches.
 */
export function LiveKitStageContent({
  joinData,
  rallyTitle,
  audioOnlyMode,
  onToggleAudioOnly,
  currentUserId,
  participantAvatars,
  isEnding,
  onEndMeeting,
  onRemoveParticipant,
  errorNotice,
  onClearError,
}: LiveKitStageProps) {
  const room = useRoomContext();
  const connectionState = useConnectionState();
  const participants = useParticipants();
  const tracks = useTracks(
    [
      { source: Track.Source.Camera, withPlaceholder: true },
      { source: Track.Source.ScreenShare, withPlaceholder: false },
    ],
    { onlySubscribed: false }
  );

  const [confirmEnd, setConfirmEnd] = useState(false);
  const [confirmRemoveId, setConfirmRemoveId] = useState<string | null>(null);
  const [removingId, setRemovingId] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [theaterMode, setTheaterMode] = useState(false);
  const [isMaximized, setIsMaximized] = useState(false);
  const shellRef = useRef<HTMLDivElement | null>(null);
  const isNativeFsActiveRef = useRef(false);
  const lastAutoScreenShareSidRef = useRef<string | null>(null);

  useEffect(() => {
    const handleFullscreenChange = () => {
      const el = shellRef.current;
      const inNativeFs = Boolean(el && document.fullscreenElement === el);
      if (inNativeFs) {
        isNativeFsActiveRef.current = true;
        setIsMaximized(true);
      } else if (isNativeFsActiveRef.current) {
        isNativeFsActiveRef.current = false;
        setIsMaximized(false);
      }
    };
    document.addEventListener('fullscreenchange', handleFullscreenChange);
    return () => {
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      if (shellRef.current && document.fullscreenElement === shellRef.current) {
        void document.exitFullscreen?.().catch(() => {});
      }
    };
  }, []);

  useEffect(() => {
    if (!isMaximized) return undefined;
    const handleKeyDown = (event: globalThis.KeyboardEvent) => {
      if (event.key === 'Escape') {
        setIsMaximized(false);
        if (shellRef.current && document.fullscreenElement === shellRef.current) {
          void document.exitFullscreen?.().catch(() => {});
        }
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isMaximized]);

  const handleToggleMaximize = async () => {
    if (isMaximized) {
      setIsMaximized(false);
      if (shellRef.current && document.fullscreenElement === shellRef.current) {
        await document.exitFullscreen?.().catch(() => {});
      }
      return;
    }
    setIsMaximized(true);
    if (shellRef.current && typeof shellRef.current.requestFullscreen === 'function') {
      await shellRef.current.requestFullscreen().catch(() => {});
    }
  };

  useEffect(() => {
    if (audioOnlyMode && room?.localParticipant) {
      void room.localParticipant.setCameraEnabled(false).catch(() => {
        // Ignore if camera is already disabled or unavailable
      });
    }
  }, [audioOnlyMode, room]);

  const handleConfirmEnd = async () => {
    setActionError(null);
    try {
      await onEndMeeting();
      setConfirmEnd(false);
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Unable to end meeting.');
    }
  };

  const handleRemove = async (targetUserId: string) => {
    setActionError(null);
    setRemovingId(targetUserId);
    try {
      await onRemoveParticipant(targetUserId);
      setConfirmRemoveId(null);
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Unable to remove participant.');
    } finally {
      setRemovingId(null);
    }
  };

  const stateLabel =
    connectionState === ConnectionState.Connected
      ? 'Live'
      : connectionState === ConnectionState.Reconnecting
        ? 'Reconnecting'
        : 'Connecting';

  const layoutContext = useMaybeLayoutContext();
  const pinnedTracks = usePinnedTracks(layoutContext);
  const rawFocusTrack = pinnedTracks[0];
  const activeFocusTrack = rawFocusTrack
    ? tracks.find((t) => isEqualTrackRef(t, rawFocusTrack)) ?? null
    : null;
  const carouselTracks = activeFocusTrack
    ? tracks.filter((track) => !isEqualTrackRef(track, activeFocusTrack))
    : [];

  const activeScreenShare = tracks
    .filter(isTrackReference)
    .find((t) => t.publication.source === Track.Source.ScreenShare && t.publication.isSubscribed);

  useEffect(() => {
    if (!layoutContext?.pin.dispatch) return;
    if (rawFocusTrack && !activeFocusTrack) {
      layoutContext.pin.dispatch({ msg: 'clear_pin' });
    }
  }, [rawFocusTrack, activeFocusTrack, layoutContext]);

  useEffect(() => {
    if (!layoutContext?.pin.dispatch) return;
    const shareSid = activeScreenShare?.publication.trackSid ?? null;
    if (shareSid && lastAutoScreenShareSidRef.current !== shareSid) {
      lastAutoScreenShareSidRef.current = shareSid;
      layoutContext.pin.dispatch({ msg: 'set_pin', trackReference: activeScreenShare! });
    } else if (!shareSid && lastAutoScreenShareSidRef.current) {
      lastAutoScreenShareSidRef.current = null;
      layoutContext.pin.dispatch({ msg: 'clear_pin' });
    }
  }, [activeScreenShare, layoutContext]);

  const hasScreenShare = tracks.some((t) => t.source === Track.Source.ScreenShare);
  const isSoloStage = !audioOnlyMode && !hasScreenShare && !activeFocusTrack && participants.length <= 1;
  const rallyId = joinData.meeting.rallyId;
  const inRouter = useInRouterContext();

  return (
    <section className="card" aria-label="Live meeting room">
      <div
        ref={shellRef}
        className={`lk-rally-shell${isMaximized ? ' is-maximized' : ''}`}
      >
        <div className="lk-rally-topbar">
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
              <span className="chip chip-success" aria-live="polite">
                {connectionState === ConnectionState.Connected && (
                  <span className="live-pulse-dot" aria-hidden="true" />
                )}
                <span>{stateLabel}</span>
              </span>
              <strong style={{ fontFamily: 'var(--font-display)', fontSize: 20 }}>
                {joinData.meeting.title || 'Team Sync'}
              </strong>
              <span className="mono-meta">{rallyTitle}</span>
            </div>
            <span className="mono-meta">
              {participants.length} participant{participants.length === 1 ? '' : 's'} active ·
              Minimize or switch tabs anytime cleanly
            </span>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
            <button
              type="button"
              className={`btn btn-sm ${audioOnlyMode ? 'btn-primary' : 'btn-secondary'}`}
              onClick={onToggleAudioOnly}
              aria-pressed={audioOnlyMode}
            >
              <Headphones size={15} aria-hidden="true" />
              <span>{audioOnlyMode ? 'Audio-only active' : 'Switch to Audio-only'}</span>
            </button>

            <button
              type="button"
              className="btn btn-secondary btn-sm lk-theater-toggle"
              onClick={() => setTheaterMode((prev) => !prev)}
              aria-pressed={theaterMode}
              title={theaterMode ? 'Show side roster next to stage' : 'Expand stage to full width'}
            >
              {theaterMode ? (
                <>
                  <Columns2 size={15} aria-hidden="true" />
                  <span>Split View</span>
                </>
              ) : (
                <>
                  <Columns2 size={15} aria-hidden="true" />
                  <span>Theater View</span>
                </>
              )}
            </button>
            <button
              type="button"
              className="btn btn-secondary btn-sm lk-maximize-toggle"
              onClick={() => void handleToggleMaximize()}
              aria-pressed={isMaximized}
              title={isMaximized ? 'Exit maximized view (Esc)' : 'Maximize meeting view'}
            >
              {isMaximized ? (
                <>
                  <Minimize2 size={15} aria-hidden="true" />
                  <span>Exit Maximize</span>
                </>
              ) : (
                <>
                  <Maximize2 size={15} aria-hidden="true" />
                  <span>Maximize</span>
                </>
              )}
            </button>

            {joinData.canManage && !confirmEnd && (
              <button
                type="button"
                className="btn btn-destructive btn-sm"
                disabled={isEnding}
                onClick={() => setConfirmEnd(true)}
              >
                <PhoneOff size={15} aria-hidden="true" />
                <span>End for Everyone</span>
              </button>
            )}
          </div>
        </div>

        {confirmEnd && (
          <div className="confirm-box" role="alert">
            <span className="confirm-text">
              End this meeting for everyone? All participants will be disconnected.
            </span>
            <div style={{ display: 'flex', gap: 8 }}>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                disabled={isEnding}
                onClick={() => setConfirmEnd(false)}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn btn-destructive btn-sm"
                disabled={isEnding}
                onClick={() => void handleConfirmEnd()}
              >
                {isEnding ? 'Ending...' : 'Confirm End'}
              </button>
            </div>
          </div>
        )}

        {(errorNotice || actionError) && (
          <div className="alert alert-danger" role="alert">
            <span>{actionError ?? errorNotice}</span>
            <button
              type="button"
              className="btn-text"
              onClick={() => {
                setActionError(null);
                onClearError();
              }}
            >
              Dismiss
            </button>
          </div>
        )}

        <div className={`lk-room-body${theaterMode ? ' is-theater' : ''}`}>
          <div className="lk-room-main">
            {audioOnlyMode ? (
              <div className="lk-audio-grid" aria-label="Audio-only meeting participants">
                {participants.map((p) => {
                  const isMicEnabled = p.isMicrophoneEnabled;
                  return (
                    <div
                      key={p.identity}
                      className={`lk-audio-tile${p.isSpeaking ? ' is-speaking' : ''}`}
                    >
                      <BuilderAvatar
                        displayName={p.name || p.identity}
                        avatarUrl={participantAvatars?.[p.identity]}
                        size="md"
                      />
                      <strong style={{ overflowWrap: 'anywhere', textAlign: 'center' }}>
                        {p.name || p.identity}
                        {p.identity === currentUserId ? ' (You)' : ''}
                      </strong>
                      <span
                        className="mono-meta"
                        style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}
                      >
                        {isMicEnabled ? (
                          <>
                            <Mic size={12} aria-hidden="true" /> Mic live
                          </>
                        ) : (
                          <>
                            <MicOff size={12} aria-hidden="true" /> Muted
                          </>
                        )}
                      </span>
                    </div>
                  );
                })}
              </div>
            ) : (
              <div
                className={`lk-video-stage${isSoloStage ? ' is-solo' : ''}${
                  hasScreenShare ? ' is-presenting' : ''
                }${activeFocusTrack ? ' is-focused' : ''}`}
                data-lk-theme="default"
              >
                {activeFocusTrack ? (
                  carouselTracks.length > 0 ? (
                    <FocusLayoutContainer>
                      <CarouselLayout tracks={carouselTracks}>
                        <ParticipantTile />
                      </CarouselLayout>
                      <FocusLayout trackRef={activeFocusTrack} />
                    </FocusLayoutContainer>
                  ) : (
                    <FocusLayout trackRef={activeFocusTrack} />
                  )
                ) : (
                  <GridLayout tracks={tracks}>
                    <ParticipantTile />
                  </GridLayout>
                )}
              </div>
            )}

            <div className="lk-rally-controls" data-lk-theme="default">
              <ControlBar
                variation="verbose"
                saveUserChoices={false}
                controls={{
                  microphone: true,
                  camera: !audioOnlyMode,
                  screenShare: !audioOnlyMode,
                  chat: false,
                  leave: true,
                  settings: false,
                }}
              />
            </div>
          </div>

          <aside className="lk-room-sidebar" aria-label="Meeting roster and workspace shortcuts">
            <section className="lk-roster-card" aria-label="Meeting participants">
              <div className="card-head">
                <h3
                  style={{
                    fontFamily: 'var(--font-display)',
                    fontSize: 17,
                    fontWeight: 700,
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 6,
                  }}
                >
                  <Users size={16} aria-hidden="true" />
                  <span>In Call ({participants.length})</span>
                </h3>
                {joinData.canManage && (
                  <span className="mono-meta">Host moderation active</span>
                )}
              </div>

              <div className="member-list">
                {participants.map((p) => {
                  const isSelf = p.identity === currentUserId;
                  const isConfirmingRemove = confirmRemoveId === p.identity;
                  return (
                    <div
                      key={p.identity}
                      className={`member-row lk-member-row${p.isSpeaking ? ' is-speaking' : ''}`}
                    >
                      <div className="member-left">
                        <BuilderAvatar
                          displayName={p.name || p.identity}
                          avatarUrl={participantAvatars?.[p.identity]}
                          size="sm"
                        />
                        <div>
                          <strong>
                            {p.name || p.identity}
                            {isSelf ? ' (You)' : ''}
                          </strong>
                          <div
                            className="mono-meta"
                            style={{ display: 'flex', alignItems: 'center', gap: 10 }}
                          >
                            <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                              {p.isMicrophoneEnabled ? <Mic size={12} /> : <MicOff size={12} />}
                              {p.isMicrophoneEnabled ? 'Mic on' : 'Muted'}
                            </span>
                            <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                              {p.isCameraEnabled ? <Video size={12} /> : <VideoOff size={12} />}
                              {p.isCameraEnabled ? 'Cam on' : 'Cam off'}
                            </span>
                          </div>
                        </div>
                      </div>

                      {joinData.canManage && !isSelf && (
                        <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                          {isConfirmingRemove ? (
                            <>
                              <button
                                type="button"
                                className="btn btn-secondary btn-sm"
                                disabled={removingId === p.identity}
                                onClick={() => setConfirmRemoveId(null)}
                              >
                                Cancel
                              </button>
                              <button
                                type="button"
                                className="btn btn-destructive btn-sm"
                                disabled={removingId === p.identity}
                                onClick={() => void handleRemove(p.identity)}
                              >
                                {removingId === p.identity ? 'Removing...' : 'Confirm Remove'}
                              </button>
                            </>
                          ) : (
                            <button
                              type="button"
                              className="btn btn-secondary btn-sm"
                              style={{ color: 'var(--destructive)' }}
                              onClick={() => setConfirmRemoveId(p.identity)}
                            >
                              <ShieldAlert size={14} aria-hidden="true" />
                              <span>Remove</span>
                            </button>
                          )}
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            </section>

            {rallyId && inRouter && (
              <div className="lk-ws-jump">
                <div className="lk-ws-jump-head">
                  <strong>Work while you talk</strong>
                  <span className="field-hint" style={{ fontSize: 12.5 }}>
                    Switching tabs keeps this call live in the floating mini dock.
                  </span>
                </div>
                <div className="lk-ws-jump-links">
                  <Link to={`/rallies/${rallyId}/workspace`} className="btn btn-secondary btn-sm">
                    <Compass size={14} aria-hidden="true" />
                    <span>Overview</span>
                  </Link>
                  <Link
                    to={`/rallies/${rallyId}/workspace/tasks`}
                    className="btn btn-secondary btn-sm"
                  >
                    <ListChecks size={14} aria-hidden="true" />
                    <span>Tasks</span>
                  </Link>
                  <Link
                    to={`/rallies/${rallyId}/workspace/resources`}
                    className="btn btn-secondary btn-sm"
                  >
                    <FolderKanban size={14} aria-hidden="true" />
                    <span>Resources</span>
                  </Link>
                  <Link
                    to={`/rallies/${rallyId}/workspace/chat`}
                    className="btn btn-secondary btn-sm"
                  >
                    <MessageSquare size={14} aria-hidden="true" />
                    <span>Chat</span>
                  </Link>
                </div>
              </div>
            )}
          </aside>
        </div>
      </div>
    </section>
  );
}

const DOCK_POS_STORAGE_KEY = 'rally.miniCallDockPos';
const DOCK_MARGIN = 8;
const KEYBOARD_NUDGE_PX = 28;

interface DockPosition {
  left: number;
  top: number;
}

function loadStoredDockPosition(): DockPosition | null {
  try {
    const raw = sessionStorage.getItem(DOCK_POS_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<DockPosition>;
    if (typeof parsed.left === 'number' && typeof parsed.top === 'number') {
      return { left: parsed.left, top: parsed.top };
    }
    return null;
  } catch {
    return null;
  }
}

function saveStoredDockPosition(pos: DockPosition | null): void {
  try {
    if (pos) {
      sessionStorage.setItem(DOCK_POS_STORAGE_KEY, JSON.stringify(pos));
    } else {
      sessionStorage.removeItem(DOCK_POS_STORAGE_KEY);
    }
  } catch {
    // Ignore storage quota/access restrictions
  }
}

function clampDockPosition(left: number, top: number, width: number, height: number): DockPosition {
  const maxLeft = Math.max(DOCK_MARGIN, window.innerWidth - width - DOCK_MARGIN);
  const maxTop = Math.max(DOCK_MARGIN, window.innerHeight - height - DOCK_MARGIN);
  return {
    left: Math.round(Math.min(Math.max(DOCK_MARGIN, left), maxLeft)),
    top: Math.round(Math.min(Math.max(DOCK_MARGIN, top), maxTop)),
  };
}

interface MiniCallDockProps {
  rallyId: string;
  rallyTitle: string;
  meetingTitle: string;
  audioOnlyMode: boolean;
  onLeave: () => void;
  errorNotice: string | null;
}

/**
 * Compact, movable docked bar shown while the user stays connected in a Rally call and works on Tasks, Chat, Resources, etc.
 */
export function MiniCallDock({
  rallyId,
  rallyTitle,
  meetingTitle,
  audioOnlyMode,
  onLeave,
  errorNotice,
}: MiniCallDockProps) {
  const room = useRoomContext();
  const connectionState = useConnectionState();
  const participants = useParticipants();
  const { isMicrophoneEnabled, isCameraEnabled } = useLocalParticipant();
  const [toggleBusy, setToggleBusy] = useState(false);

  const dockRef = useRef<HTMLElement | null>(null);
  const [dockPos, setDockPos] = useState<DockPosition | null>(() => loadStoredDockPosition());
  const [isDragging, setIsDragging] = useState(false);
  const dragOriginRef = useRef<{
    startClientX: number;
    startClientY: number;
    startLeft: number;
    startTop: number;
    width: number;
    height: number;
  } | null>(null);

  const updateDockPosition = useCallback((next: DockPosition | null) => {
    setDockPos(next);
    saveStoredDockPosition(next);
  }, []);

  useEffect(() => {
    if (!isDragging) return undefined;

    const handlePointerMove = (e: PointerEvent) => {
      const origin = dragOriginRef.current;
      if (!origin) return;
      const next = clampDockPosition(
        origin.startLeft + (e.clientX - origin.startClientX),
        origin.startTop + (e.clientY - origin.startClientY),
        origin.width,
        origin.height
      );
      updateDockPosition(next);
    };

    const handlePointerEnd = () => {
      dragOriginRef.current = null;
      setIsDragging(false);
    };

    window.addEventListener('pointermove', handlePointerMove);
    window.addEventListener('pointerup', handlePointerEnd);
    window.addEventListener('pointercancel', handlePointerEnd);
    return () => {
      window.removeEventListener('pointermove', handlePointerMove);
      window.removeEventListener('pointerup', handlePointerEnd);
      window.removeEventListener('pointercancel', handlePointerEnd);
    };
  }, [isDragging, updateDockPosition]);

  useEffect(() => {
    if (!dockPos) return undefined;
    const handleResize = () => {
      const el = dockRef.current;
      if (!el) return;
      const rect = el.getBoundingClientRect();
      setDockPos((curr) => {
        if (!curr) return null;
        const clamped = clampDockPosition(curr.left, curr.top, rect.width, rect.height);
        saveStoredDockPosition(clamped);
        return clamped;
      });
    };
    window.addEventListener('resize', handleResize);
    return () => window.removeEventListener('resize', handleResize);
  }, [dockPos !== null]);

  const handleDragStart = (e: ReactPointerEvent<HTMLDivElement>) => {
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    const el = dockRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    dragOriginRef.current = {
      startClientX: e.clientX,
      startClientY: e.clientY,
      startLeft: rect.left,
      startTop: rect.top,
      width: rect.width,
      height: rect.height,
    };
    setIsDragging(true);
  };

  const handleHandleKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    if (!['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight', 'Home'].includes(e.key)) {
      return;
    }
    e.preventDefault();
    if (e.key === 'Home') {
      updateDockPosition(null);
      return;
    }
    const el = dockRef.current;
    if (!el) return;
    const rect = el.getBoundingClientRect();
    const baseLeft = dockPos ? dockPos.left : rect.left;
    const baseTop = dockPos ? dockPos.top : rect.top;
    const dx = e.key === 'ArrowLeft' ? -KEYBOARD_NUDGE_PX : e.key === 'ArrowRight' ? KEYBOARD_NUDGE_PX : 0;
    const dy = e.key === 'ArrowUp' ? -KEYBOARD_NUDGE_PX : e.key === 'ArrowDown' ? KEYBOARD_NUDGE_PX : 0;
    updateDockPosition(clampDockPosition(baseLeft + dx, baseTop + dy, rect.width, rect.height));
  };

  const handleToggleMic = async () => {
    if (!room?.localParticipant || toggleBusy) return;
    setToggleBusy(true);
    try {
      await room.localParticipant.setMicrophoneEnabled(!isMicrophoneEnabled);
    } finally {
      setToggleBusy(false);
    }
  };

  const handleToggleCam = async () => {
    if (!room?.localParticipant || toggleBusy || audioOnlyMode) return;
    setToggleBusy(true);
    try {
      await room.localParticipant.setCameraEnabled(!isCameraEnabled);
    } finally {
      setToggleBusy(false);
    }
  };

  const statusText =
    connectionState === ConnectionState.Connected
      ? 'Live'
      : connectionState === ConnectionState.Reconnecting
        ? 'Reconnecting'
        : 'Connecting';

  return (
    <aside
      ref={dockRef}
      className={`mini-call-dock${dockPos ? ' is-positioned' : ''}${isDragging ? ' is-dragging' : ''}`}
      style={dockPos ? { left: dockPos.left, top: dockPos.top } : undefined}
      aria-label="Ongoing call controls"
    >
      <div
        className="mini-call-head mini-call-drag-handle"
        role="button"
        tabIndex={0}
        aria-label="Move call controls bar (drag or use arrow keys; double-click or press Home to reset)"
        title="Drag to move (double-click to reset position)"
        onPointerDown={handleDragStart}
        onDoubleClick={() => updateDockPosition(null)}
        onKeyDown={handleHandleKeyDown}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 8, minWidth: 0 }}>
          <GripHorizontal size={15} className="mini-call-grip" aria-hidden="true" />
          <span
            className="chip chip-success"
            style={{ padding: '2px 8px', fontSize: 11, display: 'inline-flex', alignItems: 'center', gap: 5 }}
          >
            {connectionState === ConnectionState.Connected && (
              <span className="live-pulse-dot" aria-hidden="true" />
            )}
            <span>{statusText}</span>
          </span>
          <strong style={{ fontSize: 14, overflowWrap: 'anywhere' }}>{rallyTitle}</strong>
        </div>
        <span className="mono-meta" style={{ whiteSpace: 'nowrap' }}>
          {participants.length} in call
        </span>
      </div>

      <div className="field-hint" style={{ fontSize: 13 }}>
        {meetingTitle}
        {audioOnlyMode ? ' · Audio-only' : ''}
      </div>

      {errorNotice && (
        <div style={{ fontSize: 12.5, color: 'var(--destructive)' }} role="alert">
          {errorNotice}
        </div>
      )}

      <div className="mini-call-actions">
        <button
          type="button"
          className={`btn btn-sm ${isMicrophoneEnabled ? 'btn-secondary' : 'btn-destructive'}`}
          disabled={toggleBusy}
          onClick={() => void handleToggleMic()}
          aria-pressed={isMicrophoneEnabled}
          aria-label={isMicrophoneEnabled ? 'Mute microphone' : 'Unmute microphone'}
        >
          {isMicrophoneEnabled ? <Mic size={14} aria-hidden="true" /> : <MicOff size={14} aria-hidden="true" />}
          <span>{isMicrophoneEnabled ? 'Mic' : 'Muted'}</span>
        </button>

        {!audioOnlyMode && (
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            disabled={toggleBusy}
            onClick={() => void handleToggleCam()}
            aria-pressed={isCameraEnabled}
            aria-label={isCameraEnabled ? 'Turn camera off' : 'Turn camera on'}
          >
            {isCameraEnabled ? <Video size={14} aria-hidden="true" /> : <VideoOff size={14} aria-hidden="true" />}
            <span>{isCameraEnabled ? 'Cam' : 'Cam Off'}</span>
          </button>
        )}

        <Link
          to={`/rallies/${rallyId}/workspace/meetings`}
          className="btn btn-primary btn-sm"
        >
          <span>Return</span>
          <ArrowUpRight size={14} aria-hidden="true" />
        </Link>

        <button
          type="button"
          className="btn btn-secondary btn-sm"
          style={{ color: 'var(--destructive)' }}
          onClick={onLeave}
          aria-label="Leave call"
        >
          <PhoneOff size={14} aria-hidden="true" />
          <span>Leave</span>
        </button>
      </div>
    </aside>
  );
}

interface RoomBoundaryProps {
  children: ReactNode;
  onExit: () => void;
}

interface RoomBoundaryState {
  errorMessage: string | null;
}

export class MeetingRoomErrorBoundary extends Component<RoomBoundaryProps, RoomBoundaryState> {
  state: RoomBoundaryState = { errorMessage: null };

  static getDerivedStateFromError(error: Error): RoomBoundaryState {
    return { errorMessage: error?.message || 'Unable to initialize the live meeting room.' };
  }

  render() {
    if (this.state.errorMessage) {
      return (
        <section className="card" aria-label="Meeting room error">
          <div className="alert alert-danger" role="alert">
            <div>
              <strong>Could not open meeting room</strong>
              <div style={{ marginTop: 4 }}>{this.state.errorMessage}</div>
            </div>
          </div>
          <div>
            <button type="button" className="btn btn-secondary btn-sm" onClick={this.props.onExit}>
              Return to Meetings Lobby
            </button>
          </div>
        </section>
      );
    }
    return this.props.children;
  }
}

interface LiveKitMeetingRoomProps {
  joinData: JoinMeetingResponse;
  rallyTitle: string;
  initialAudioOnly: boolean;
  initialMicOn: boolean;
  initialCameraOn: boolean;
  currentUserId: string;
  isEnding: boolean;
  onLeave: (reasonMessage?: string) => void;
  onEndMeeting: () => Promise<void>;
  onRemoveParticipant: (userId: string) => Promise<void>;
}

/**
 * Standalone wrapper retained for direct component testing and isolated renders.
 */
export function LiveKitMeetingRoom({
  joinData,
  rallyTitle,
  initialAudioOnly,
  initialMicOn,
  initialCameraOn,
  currentUserId,
  isEnding,
  onLeave,
  onEndMeeting,
  onRemoveParticipant,
}: LiveKitMeetingRoomProps) {
  const [audioOnlyMode, setAudioOnlyMode] = useState(initialAudioOnly);
  const [roomError, setRoomError] = useState<string | null>(null);

  return (
    <MeetingRoomErrorBoundary onExit={() => onLeave()}>
      <LiveKitRoom
        serverUrl={joinData.livekitUrl}
        token={joinData.livekitToken}
        connect={true}
        audio={initialMicOn}
        video={audioOnlyMode ? false : initialCameraOn}
        onDisconnected={(reason) => onLeave(disconnectReasonMessage(reason))}
        onError={(err) => setRoomError(err.message || 'Audio/video connection encountered an error.')}
        onMediaDeviceFailure={(_failure, kind) =>
          setRoomError(
            `Could not access your ${kind === 'videoinput' ? 'camera' : 'microphone'}. Check browser permissions.`
          )
        }
      >
        <LayoutContextProvider>
          <RoomAudioRenderer />
          <LiveKitStageContent
            joinData={joinData}
            rallyTitle={rallyTitle}
            audioOnlyMode={audioOnlyMode}
            onToggleAudioOnly={() => setAudioOnlyMode((prev) => !prev)}
            currentUserId={currentUserId}
            isEnding={isEnding}
            onEndMeeting={onEndMeeting}
            onRemoveParticipant={onRemoveParticipant}
            errorNotice={roomError}
            onClearError={() => setRoomError(null)}
          />
        </LayoutContextProvider>
      </LiveKitRoom>
    </MeetingRoomErrorBoundary>
  );
}
