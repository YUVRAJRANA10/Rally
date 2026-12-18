import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import { Client } from '@stomp/stompjs';
import { useQueryClient } from '@tanstack/react-query';
import { API_BASE_URL, refreshSessionCookies } from '../api/client';
import { endRallyMeeting, syncMeetingPresence } from '../api/endpoints';
import type { JoinMeetingResponse, MeetingStatusEvent } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { buildStompWebSocketUrl } from '../utils/websocket';

export interface ActiveMeetingSession {
  rallyId: string;
  rallyTitle: string;
  joinData: JoinMeetingResponse;
  audioOnly: boolean;
  initialMicOn: boolean;
  initialCameraOn: boolean;
}

interface MeetingSessionContextValue {
  activeCall: ActiveMeetingSession | null;
  callNotice: string | null;
  stageTarget: HTMLElement | null;
  isEndingCall: boolean;
  endCallError: string | null;
  setStageTarget: (el: HTMLElement | null) => void;
  startOrJoinCall: (session: ActiveMeetingSession) => void;
  toggleAudioOnly: () => void;
  leaveCall: (reasonMessage?: string) => void;
  endActiveCall: () => Promise<void>;
  clearCallNotice: () => void;
  clearEndCallError: () => void;
}

const MeetingSessionContext = createContext<MeetingSessionContextValue | null>(null);

export function MeetingSessionProvider({ children }: { children: ReactNode }) {
  const { user, isAuthenticated } = useAuth();
  const queryClient = useQueryClient();

  const [activeCall, setActiveCall] = useState<ActiveMeetingSession | null>(null);
  const [callNotice, setCallNotice] = useState<string | null>(null);
  const [stageTarget, setStageTarget] = useState<HTMLElement | null>(null);
  const [isEndingCall, setIsEndingCall] = useState(false);
  const [endCallError, setEndCallError] = useState<string | null>(null);

  const activeCallRef = useRef<ActiveMeetingSession | null>(null);
  activeCallRef.current = activeCall;
  const syncTimersRef = useRef<number[]>([]);

  useEffect(() => {
    return () => {
      syncTimersRef.current.forEach((timerId) => window.clearTimeout(timerId));
      syncTimersRef.current = [];
    };
  }, []);

  // Enforce boundary: signing out or losing auth immediately tears down any active call.
  useEffect(() => {
    if (!isAuthenticated || !user) {
      setActiveCall(null);
      setStageTarget(null);
      setEndCallError(null);
    }
  }, [isAuthenticated, user?.id]);

  // Listen to live meeting lifecycle updates for the active call's Rally across all routes.
  const activeRallyId = activeCall?.rallyId ?? null;
  const activeMeetingId = activeCall?.joinData.meeting.id ?? null;

  useEffect(() => {
    if (!isAuthenticated || !user || !activeRallyId || !activeMeetingId) {
      return;
    }

    let subscribed = true;
    const client = new Client({
      brokerURL: buildStompWebSocketUrl(API_BASE_URL),
      reconnectDelay: 5000,
      heartbeatIncoming: 15000,
      heartbeatOutgoing: 15000,
      beforeConnect: async () => {
        try {
          await refreshSessionCookies();
        } catch {
          // Handshake/REST guards handle expired sessions
        }
      },
      onConnect: () => {
        if (!subscribed) return;
        client.subscribe(`/topic/rally.${activeRallyId}.meetings`, (frame) => {
          if (!subscribed) return;
          try {
            const event = JSON.parse(frame.body) as MeetingStatusEvent;
            queryClient.invalidateQueries({ queryKey: ['workspace-meetings', activeRallyId] });
            queryClient.invalidateQueries({ queryKey: ['workspace-overview', activeRallyId] });
            if (event.eventType === 'ENDED' && event.meeting.id === activeMeetingId) {
              setActiveCall(null);
              setCallNotice(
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
      subscribed = false;
      void client.deactivate();
    };
  }, [isAuthenticated, user?.id, activeRallyId, activeMeetingId, queryClient]);

  const startOrJoinCall = useCallback((session: ActiveMeetingSession) => {
    setCallNotice(null);
    setEndCallError(null);
    setActiveCall(session);
  }, []);

  const toggleAudioOnly = useCallback(() => {
    setActiveCall((prev) => (prev ? { ...prev, audioOnly: !prev.audioOnly } : null));
  }, []);

  const leaveCall = useCallback(
    (reasonMessage?: string) => {
      const current = activeCallRef.current;
      setActiveCall(null);
      setEndCallError(null);
      if (reasonMessage) {
        setCallNotice(reasonMessage);
      }
      if (current) {
        const meetingId = current.joinData.meeting.id;
        const rallyId = current.rallyId;
        queryClient.invalidateQueries({ queryKey: ['workspace-meetings', rallyId] });
        queryClient.invalidateQueries({ queryKey: ['workspace-overview', rallyId] });

        const timerId = window.setTimeout(() => {
          syncTimersRef.current = syncTimersRef.current.filter((id) => id !== timerId);
          void Promise.resolve(syncMeetingPresence(meetingId))
            .then(() => {
              queryClient.invalidateQueries({ queryKey: ['workspace-meetings', rallyId] });
              queryClient.invalidateQueries({ queryKey: ['workspace-overview', rallyId] });
            })
            .catch(() => {
              // Best-effort presence sync; backend scheduler sweeps empty rooms every 10s.
            });
        }, 900);
        syncTimersRef.current.push(timerId);
      }
    },
    [queryClient]
  );

  const endActiveCall = useCallback(async () => {
    const current = activeCallRef.current;
    if (!current) return;
    setIsEndingCall(true);
    setEndCallError(null);
    try {
      await endRallyMeeting(current.joinData.meeting.id);
      setActiveCall(null);
      setCallNotice('Meeting ended for everyone.');
      queryClient.invalidateQueries({ queryKey: ['workspace-meetings', current.rallyId] });
      queryClient.invalidateQueries({ queryKey: ['workspace-overview', current.rallyId] });
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Unable to end meeting.';
      setEndCallError(message);
      throw err;
    } finally {
      setIsEndingCall(false);
    }
  }, [queryClient]);

  const clearCallNotice = useCallback(() => setCallNotice(null), []);
  const clearEndCallError = useCallback(() => setEndCallError(null), []);

  const value = useMemo<MeetingSessionContextValue>(
    () => ({
      activeCall,
      callNotice,
      stageTarget,
      isEndingCall,
      endCallError,
      setStageTarget,
      startOrJoinCall,
      toggleAudioOnly,
      leaveCall,
      endActiveCall,
      clearCallNotice,
      clearEndCallError,
    }),
    [
      activeCall,
      callNotice,
      stageTarget,
      isEndingCall,
      endCallError,
      startOrJoinCall,
      toggleAudioOnly,
      leaveCall,
      endActiveCall,
      clearCallNotice,
      clearEndCallError,
    ]
  );

  return (
    <MeetingSessionContext.Provider value={value}>{children}</MeetingSessionContext.Provider>
  );
}

export function useMeetingSession(): MeetingSessionContextValue {
  const ctx = useContext(MeetingSessionContext);
  if (!ctx) {
    throw new Error('useMeetingSession must be used inside MeetingSessionProvider');
  }
  return ctx;
}
