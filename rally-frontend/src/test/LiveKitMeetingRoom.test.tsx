import { fireEvent, render, screen } from '@testing-library/react';
import { beforeAll, describe, expect, it, vi } from 'vitest';
import { LiveKitMeetingRoom } from '../components/LiveKitMeetingRoom';

beforeAll(() => {
  globalThis.ResizeObserver = class {
    observe() {}
    unobserve() {}
    disconnect() {}
  };
  Object.defineProperty(window, 'matchMedia', {
    writable: true,
    value: vi.fn().mockImplementation((query: string) => ({
      matches: false,
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    })),
  });
});

describe('LiveKitMeetingRoom real SDK mount', () => {
  it('mounts LiveKitRoom, LayoutContextProvider, GridLayout, ParticipantTile, and ControlBar cleanly', () => {
    const fakeHeader = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
    const fakePayload = btoa(
      JSON.stringify({
        iss: 'APITest',
        sub: 'user-1',
        exp: Math.floor(Date.now() / 1000) + 3600,
        video: { roomJoin: true, room: 'rally-rally-1-meet-1' },
      })
    );
    const fakeToken = `${fakeHeader}.${fakePayload}.sig`;

    render(
      <LiveKitMeetingRoom
        joinData={{
          meeting: {
            id: 'meet-1',
            rallyId: 'rally-1',
            createdBy: 'user-1',
            createdByDisplayName: 'Yuvraj Singh',
            createdByUsername: 'yuvraj-singh',
            endedBy: null,
            endedByDisplayName: null,
            endedByUsername: null,
            livekitRoom: 'rally-rally-1-meet-1',
            title: 'Team Sync',
            startedAt: '2026-12-18T10:00:00Z',
            endedAt: null,
            isActive: true,
            canManage: true,
          },
          livekitUrl: 'wss://rally-g6ej20vu.livekit.cloud',
          livekitToken: fakeToken,
          expiresAt: '2026-12-18T11:00:00Z',
          canManage: true,
        }}
        rallyTitle="CrossSense"
        initialAudioOnly={false}
        initialMicOn={true}
        initialCameraOn={false}
        currentUserId="user-1"
        isEnding={false}
        onLeave={vi.fn()}
        onEndMeeting={vi.fn().mockResolvedValue(undefined)}
        onRemoveParticipant={vi.fn().mockResolvedValue(undefined)}
      />
    );

    expect(screen.queryByText(/Could not open meeting room/i)).not.toBeInTheDocument();
    expect(screen.getByText('Team Sync')).toBeInTheDocument();
    expect(screen.getByText(/In Call/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /End for Everyone/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Switch to Audio-only/i }));
    expect(screen.getByLabelText('Audio-only meeting participants')).toBeInTheDocument();
  });
});
