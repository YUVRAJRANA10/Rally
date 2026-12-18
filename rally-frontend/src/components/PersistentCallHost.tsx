import { useCallback, useEffect, useRef, useState } from 'react';
import { LayoutContextProvider, LiveKitRoom, RoomAudioRenderer } from '@livekit/components-react';
import { useQueryClient } from '@tanstack/react-query';
import { DisconnectReason } from 'livekit-client';
import { createPortal } from 'react-dom';
import { removeMeetingParticipant, syncMeetingPresence } from '../api/endpoints';
import type { WorkspaceOverviewResponse } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useMeetingSession } from '../meeting/MeetingSessionContext';
import {
  LiveKitStageContent,
  MeetingRoomErrorBoundary,
  MiniCallDock,
  disconnectReasonMessage,
} from './LiveKitMeetingRoom';

/**
 * Lazy-loaded persistent WebRTC room host mounted above <AppRoutes /> when a call is active.
 * Keeps a single LiveKit connection alive while users work in Tasks, Chat, Resources, or Overview.
 */
export function PersistentCallHost() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const {
    activeCall,
    stageTarget,
    isEndingCall,
    endCallError,
    toggleAudioOnly,
    leaveCall,
    endActiveCall,
    clearEndCallError,
  } = useMeetingSession();

  const [roomError, setRoomError] = useState<string | null>(null);

  const leaveCallRef = useRef(leaveCall);
  leaveCallRef.current = leaveCall;
  const connectSyncTimerRef = useRef<number | null>(null);

  useEffect(() => {
    setRoomError(null);
  }, [activeCall?.joinData.meeting.id]);

  useEffect(() => {
    return () => {
      if (connectSyncTimerRef.current !== null) {
        window.clearTimeout(connectSyncTimerRef.current);
        connectSyncTimerRef.current = null;
      }
    };
  }, []);

  const handleConnected = useCallback(() => {
    const meetingId = activeCall?.joinData.meeting.id;
    const rallyId = activeCall?.rallyId;
    if (!meetingId || !rallyId) return;
    if (connectSyncTimerRef.current !== null) {
      window.clearTimeout(connectSyncTimerRef.current);
    }
    connectSyncTimerRef.current = window.setTimeout(() => {
      connectSyncTimerRef.current = null;
      void Promise.resolve(syncMeetingPresence(meetingId))
        .then(() => {
          queryClient.invalidateQueries({ queryKey: ['workspace-meetings', rallyId] });
        })
        .catch(() => {
          // Scheduler reconciles periodically if sync fails
        });
    }, 1000);
  }, [activeCall?.joinData.meeting.id, activeCall?.rallyId, queryClient]);

  const handleDisconnected = useCallback((reason?: DisconnectReason) => {
    leaveCallRef.current(disconnectReasonMessage(reason));
  }, []);

  const handleRoomError = useCallback((err: Error) => {
    setRoomError(err.message || 'Audio/video connection encountered an error.');
  }, []);

  const handleMediaDeviceFailure = useCallback((_failure: unknown, kind?: MediaDeviceKind) => {
    setRoomError(
      `Could not access your ${kind === 'videoinput' ? 'camera' : 'microphone'}. Check browser permissions.`
    );
  }, []);

  const handleClearError = useCallback(() => {
    setRoomError(null);
    clearEndCallError();
  }, [clearEndCallError]);

  if (!activeCall || !user) {
    return null;
  }

  const combinedError = endCallError ?? roomError;
  const overview = queryClient.getQueryData<WorkspaceOverviewResponse>([
    'workspace-overview',
    activeCall.rallyId,
  ]);
  const participantAvatars: Record<string, string | null | undefined> = {};
  for (const m of overview?.members ?? []) {
    participantAvatars[m.userId] = m.avatarUrl;
  }
  if (user.avatarUrl) {
    participantAvatars[user.id] = user.avatarUrl;
  }

  return (
    <MeetingRoomErrorBoundary onExit={() => leaveCall()}>
      <LiveKitRoom
        key={activeCall.joinData.meeting.id}
        serverUrl={activeCall.joinData.livekitUrl}
        token={activeCall.joinData.livekitToken}
        connect={true}
        audio={activeCall.initialMicOn}
        video={activeCall.audioOnly ? false : activeCall.initialCameraOn}
        onConnected={handleConnected}
        onDisconnected={handleDisconnected}
        onError={handleRoomError}
        onMediaDeviceFailure={handleMediaDeviceFailure}
      >
        <LayoutContextProvider>
          <RoomAudioRenderer />
          {stageTarget ? (
            createPortal(
              <LiveKitStageContent
                joinData={activeCall.joinData}
                rallyTitle={activeCall.rallyTitle}
                audioOnlyMode={activeCall.audioOnly}
                onToggleAudioOnly={toggleAudioOnly}
                currentUserId={user.id}
                participantAvatars={participantAvatars}
                isEnding={isEndingCall}
                onEndMeeting={endActiveCall}
                onRemoveParticipant={async (targetUserId) => {
                  await removeMeetingParticipant(activeCall.joinData.meeting.id, targetUserId);
                  queryClient.invalidateQueries({
                    queryKey: ['workspace-meetings', activeCall.rallyId],
                  });
                }}
                errorNotice={combinedError}
                onClearError={handleClearError}
              />,
              stageTarget
            )
          ) : (
            <MiniCallDock
              rallyId={activeCall.rallyId}
              rallyTitle={activeCall.rallyTitle}
              meetingTitle={activeCall.joinData.meeting.title || 'Team Sync'}
              audioOnlyMode={activeCall.audioOnly}
              onLeave={() => leaveCall('You left the meeting.')}
              errorNotice={combinedError}
            />
          )}
        </LayoutContextProvider>
      </LiveKitRoom>
    </MeetingRoomErrorBoundary>
  );
}
