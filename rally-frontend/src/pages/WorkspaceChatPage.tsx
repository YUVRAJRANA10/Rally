import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent, type KeyboardEvent } from 'react';
import { Client } from '@stomp/stompjs';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Send } from 'lucide-react';
import { API_BASE_URL, refreshSessionCookies } from '../api/client';
import {
  deleteChatMessage,
  fetchChatHistory,
  fetchChatUnreadCount,
  markChatAsRead,
  sendChatMessageRest,
} from '../api/endpoints';
import type { ChatMessageResponse, TypingIndicatorEvent } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorBanner } from '../components/Feedback';
import { BuilderAvatar } from '../components/BuilderAvatar';
import { BuilderIdentityLink } from '../components/HandleBadge';
import { useWorkspaceOverview } from '../layouts/WorkspaceLayout';
import { formatDateTimeShort } from '../utils/formatters';
import { buildStompWebSocketUrl } from '../utils/websocket';

const MESSAGE_MAX = 4000;

type ConnectionStatus = 'connecting' | 'connected' | 'reconnecting';

function mergeChronologicalMessages(
  existing: ChatMessageResponse[],
  incoming: ChatMessageResponse[]
): ChatMessageResponse[] {
  const byId = new Map<string, ChatMessageResponse>();
  for (const msg of existing) {
    if (!msg.isDeleted) {
      byId.set(msg.id, msg);
    }
  }
  for (const msg of incoming) {
    if (msg.isDeleted) {
      byId.delete(msg.id);
    } else {
      byId.set(msg.id, msg);
    }
  }
  return Array.from(byId.values()).sort((a, b) => {
    const timeDiff = new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime();
    if (timeDiff !== 0) return timeDiff;
    return a.id.localeCompare(b.id);
  });
}

export function WorkspaceChatPage() {
  const { overview } = useWorkspaceOverview();
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const { rally } = overview;

  const [messages, setMessages] = useState<ChatMessageResponse[]>([]);
  const [historyLoading, setHistoryLoading] = useState(true);
  const [historyError, setHistoryError] = useState<string | null>(null);
  const [hasMore, setHasMore] = useState(false);
  const [oldestCursor, setOldestCursor] = useState<string | null>(null);
  const [loadingOlder, setLoadingOlder] = useState(false);

  const [initialUnreadCount, setInitialUnreadCount] = useState(0);
  const [initialLastReadAt, setInitialLastReadAt] = useState<string | null>(null);

  const [connectionStatus, setConnectionStatus] = useState<ConnectionStatus>('connecting');
  const [typingUsers, setTypingUsers] = useState<
    Record<string, { displayName: string; expiresAt: number }>
  >({});

  const [draft, setDraft] = useState('');
  const [sendError, setSendError] = useState<string | null>(null);
  const [isSendingRest, setIsSendingRest] = useState(false);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);

  const historyRef = useRef<HTMLDivElement | null>(null);
  const stompClientRef = useRef<Client | null>(null);
  const latestTimestampRef = useRef<string | null>(null);
  const hasConnectedOnceRef = useRef(false);
  const lastTypingSentAtRef = useRef(0);
  const stopTypingTimerRef = useRef<number | null>(null);

  const isOwner = rally.currentUserRole === 'OWNER';
  const isReadOnly = rally.status === 'ARCHIVED' || rally.status === 'CANCELLED';

  useEffect(() => {
    if (messages.length > 0) {
      latestTimestampRef.current = messages[messages.length - 1].createdAt;
    }
  }, [messages]);

  const scrollToBottom = useCallback(() => {
    const el = historyRef.current;
    if (!el) return;
    el.scrollTop = el.scrollHeight;
  }, []);

  const isNearBottom = useCallback(() => {
    const el = historyRef.current;
    if (!el) return true;
    return el.scrollHeight - el.scrollTop - el.clientHeight < 140;
  }, []);

  const markReadNow = useCallback(async () => {
    try {
      await markChatAsRead(rally.id);
      queryClient.setQueryData(['workspace-chat-unread', rally.id], {
        unreadCount: 0,
        lastReadAt: new Date().toISOString(),
      });
    } catch {
      // Ignore non-critical read marker failure; chat continues normally
    }
  }, [rally.id, queryClient]);

  const loadInitialChat = useCallback(async () => {
    setHistoryLoading(true);
    setHistoryError(null);
    try {
      const [unreadInfo, history] = await Promise.all([
        fetchChatUnreadCount(rally.id).catch(() => ({ unreadCount: 0, lastReadAt: null })),
        fetchChatHistory(rally.id, { limit: 50 }),
      ]);

      setInitialUnreadCount(unreadInfo.unreadCount);
      setInitialLastReadAt(unreadInfo.lastReadAt);
      setMessages(mergeChronologicalMessages([], history.messages));
      setHasMore(history.hasMore);
      setOldestCursor(history.nextCursor);

      window.requestAnimationFrame(scrollToBottom);

      if (unreadInfo.unreadCount > 0) {
        void markReadNow();
      }
    } catch (err) {
      setHistoryError(err instanceof Error ? err.message : 'Could not load chat messages.');
    } finally {
      setHistoryLoading(false);
    }
  }, [rally.id, markReadNow, scrollToBottom]);

  useEffect(() => {
    void loadInitialChat();
  }, [loadInitialChat]);

  // Prune stale typing indicators if another member stops without sending typing=false
  useEffect(() => {
    const timer = window.setInterval(() => {
      const now = Date.now();
      setTypingUsers((prev) => {
        let changed = false;
        const next: Record<string, { displayName: string; expiresAt: number }> = {};
        for (const [id, info] of Object.entries(prev)) {
          if (info.expiresAt > now) {
            next[id] = info;
          } else {
            changed = true;
          }
        }
        return changed ? next : prev;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, []);

  // Connect STOMP over browser WebSocket for live chat + typing + reconnect catch-up
  useEffect(() => {
    let active = true;
    hasConnectedOnceRef.current = false;
    setConnectionStatus('connecting');

    const client = new Client({
      brokerURL: buildStompWebSocketUrl(API_BASE_URL),
      reconnectDelay: 4000,
      heartbeatIncoming: 15000,
      heartbeatOutgoing: 15000,
      beforeConnect: async () => {
        if (hasConnectedOnceRef.current) {
          try {
            await refreshSessionCookies();
          } catch {
            // Reconnect attempt will fail cleanly and fall back to REST if session ended
          }
        }
      },
      onConnect: () => {
        if (!active) return;
        const isReconnect = hasConnectedOnceRef.current;
        hasConnectedOnceRef.current = true;
        setConnectionStatus('connected');

        client.subscribe(`/topic/rally.${rally.id}.chat`, (frame) => {
          if (!active) return;
          try {
            const incoming = JSON.parse(frame.body) as ChatMessageResponse;
            const shouldAutoScroll = isNearBottom() || incoming.senderId === user?.id;
            setMessages((prev) => mergeChronologicalMessages(prev, [incoming]));
            setTypingUsers((prev) => {
              if (!incoming.senderId || !prev[incoming.senderId]) return prev;
              const next = { ...prev };
              delete next[incoming.senderId];
              return next;
            });
            if (shouldAutoScroll) {
              window.requestAnimationFrame(scrollToBottom);
            }
            if (incoming.senderId !== user?.id) {
              void markReadNow();
            }
          } catch {
            // Ignore malformed frame
          }
        });

        client.subscribe(`/topic/rally.${rally.id}.typing`, (frame) => {
          if (!active) return;
          try {
            const event = JSON.parse(frame.body) as TypingIndicatorEvent;
            if (!event.userId || event.userId === user?.id) return;
            setTypingUsers((prev) => {
              const next = { ...prev };
              if (event.typing) {
                next[event.userId] = {
                  displayName: event.displayName || 'Teammate',
                  expiresAt: Date.now() + 3500,
                };
              } else {
                delete next[event.userId];
              }
              return next;
            });
          } catch {
            // Ignore malformed frame
          }
        });

        // Catch up any missed messages since last seen timestamp on reconnect
        if (isReconnect && latestTimestampRef.current) {
          fetchChatHistory(rally.id, { since: latestTimestampRef.current })
            .then((catchUp) => {
              if (!active || catchUp.messages.length === 0) return;
              const shouldAutoScroll = isNearBottom();
              setMessages((prev) => mergeChronologicalMessages(prev, catchUp.messages));
              if (shouldAutoScroll) {
                window.requestAnimationFrame(scrollToBottom);
              }
              void markReadNow();
            })
            .catch(() => {
              // Ignore catch-up failure; next cycle or manual reload handles it
            });
        }
      },
      onWebSocketClose: () => {
        if (!active) return;
        setConnectionStatus('reconnecting');
      },
      onStompError: () => {
        if (!active) return;
        setConnectionStatus('reconnecting');
      },
    });

    stompClientRef.current = client;
    client.activate();

    return () => {
      active = false;
      if (stopTypingTimerRef.current) {
        window.clearTimeout(stopTypingTimerRef.current);
      }
      if (client.connected) {
        try {
          client.publish({
            destination: `/app/rally.${rally.id}.typing`,
            body: JSON.stringify({ typing: false }),
          });
        } catch {
          // Ignore teardown publish error
        }
      }
      stompClientRef.current = null;
      void client.deactivate();
    };
  }, [rally.id, user?.id, isNearBottom, scrollToBottom, markReadNow]);

  const handleLoadOlder = async () => {
    if (!oldestCursor || loadingOlder) return;
    setLoadingOlder(true);
    setHistoryError(null);
    const el = historyRef.current;
    const prevScrollHeight = el?.scrollHeight ?? 0;

    try {
      const older = await fetchChatHistory(rally.id, { before: oldestCursor, limit: 50 });
      setMessages((prev) => mergeChronologicalMessages(prev, older.messages));
      setHasMore(older.hasMore);
      setOldestCursor(older.nextCursor);

      window.requestAnimationFrame(() => {
        if (el) {
          el.scrollTop = el.scrollHeight - prevScrollHeight;
        }
      });
    } catch (err) {
      setHistoryError(err instanceof Error ? err.message : 'Could not load older messages.');
    } finally {
      setLoadingOlder(false);
    }
  };

  const deleteMutation = useMutation({
    mutationFn: (messageId: string) => deleteChatMessage(rally.id, messageId),
    onSuccess: (_void, deletedId) => {
      setConfirmDeleteId(null);
      setMessages((prev) => prev.filter((msg) => msg.id !== deletedId));
      queryClient.invalidateQueries({ queryKey: ['workspace-chat-unread', rally.id] });
    },
  });

  const emitTypingSignal = (typing: boolean) => {
    const client = stompClientRef.current;
    if (!client?.connected) return;
    try {
      client.publish({
        destination: `/app/rally.${rally.id}.typing`,
        body: JSON.stringify({ typing }),
      });
    } catch {
      // Ignore ephemeral typing signal error
    }
  };

  const handleDraftChange = (nextValue: string) => {
    setDraft(nextValue);
    if (sendError) {
      setSendError(null);
    }

    if (nextValue.trim()) {
      const now = Date.now();
      if (now - lastTypingSentAtRef.current > 2000) {
        lastTypingSentAtRef.current = now;
        emitTypingSignal(true);
      }
      if (stopTypingTimerRef.current) {
        window.clearTimeout(stopTypingTimerRef.current);
      }
      stopTypingTimerRef.current = window.setTimeout(() => {
        emitTypingSignal(false);
      }, 2500);
    } else {
      if (stopTypingTimerRef.current) {
        window.clearTimeout(stopTypingTimerRef.current);
      }
      emitTypingSignal(false);
    }
  };

  const sendMessage = async () => {
    if (isReadOnly) return;
    const trimmed = draft.trim();
    if (!trimmed || isSendingRest) return;
    if (trimmed.length > MESSAGE_MAX) {
      setSendError(`Message must be at most ${MESSAGE_MAX} characters.`);
      return;
    }

    setSendError(null);
    if (stopTypingTimerRef.current) {
      window.clearTimeout(stopTypingTimerRef.current);
    }
    emitTypingSignal(false);

    const client = stompClientRef.current;
    if (client?.connected) {
      try {
        client.publish({
          destination: `/app/rally.${rally.id}.chat`,
          body: JSON.stringify({ content: trimmed }),
        });
        setDraft('');
        window.requestAnimationFrame(scrollToBottom);
        return;
      } catch {
        // Fall through to REST fallback
      }
    }

    setIsSendingRest(true);
    try {
      const saved = await sendChatMessageRest(rally.id, trimmed);
      setMessages((prev) => mergeChronologicalMessages(prev, [saved]));
      setDraft('');
      window.requestAnimationFrame(scrollToBottom);
    } catch (err) {
      setSendError(err instanceof Error ? err.message : 'Message could not be sent.');
    } finally {
      setIsSendingRest(false);
    }
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void sendMessage();
  };

  const handleTextareaKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      void sendMessage();
    }
  };

  const firstUnreadMessageId = useMemo(() => {
    if (initialUnreadCount <= 0) return null;
    const lastReadMs = initialLastReadAt ? new Date(initialLastReadAt).getTime() : 0;
    const match = messages.find(
      (m) => m.senderId !== user?.id && new Date(m.createdAt).getTime() > lastReadMs
    );
    return match?.id ?? null;
  }, [initialUnreadCount, initialLastReadAt, messages, user?.id]);

  const activeTypers = Object.values(typingUsers).map((t) => t.displayName);

  return (
    <section className="chat-card" aria-label="Team chat">
      <div className="chat-topbar">
        <div style={{ display: 'flex', alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
          <strong style={{ fontSize: 15, color: 'var(--ink-primary)' }}>Team Chat</strong>
          {connectionStatus === 'connected' ? (
            <span className="chat-live-indicator">
              <span className="live-pulse-dot" aria-hidden="true" />
              <span>Live</span>
            </span>
          ) : connectionStatus === 'connecting' ? (
            <span className="chip chip-neutral">Connecting…</span>
          ) : (
            <span className="chip chip-marigold">Reconnecting… messages still send</span>
          )}
          {hasMore && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              disabled={loadingOlder}
              onClick={handleLoadOlder}
            >
              {loadingOlder ? 'Loading older...' : 'Load older messages'}
            </button>
          )}
        </div>

        <button
          type="button"
          className="btn btn-secondary btn-sm"
          onClick={() => void loadInitialChat()}
          disabled={historyLoading}
        >
          Refresh
        </button>
      </div>

      {deleteMutation.error && (
        <div style={{ padding: '12px 20px 0' }}>
          <ErrorBanner title="Could not delete message" message={deleteMutation.error.message} />
        </div>
      )}

      {historyError && (
        <div style={{ padding: '16px 20px 0' }}>
          <ErrorBanner
            title="Could not load team chat"
            message={historyError}
            onRetry={() => void loadInitialChat()}
          />
        </div>
      )}

      <div ref={historyRef} className="chat-history" aria-live="polite">
        {historyLoading && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }} aria-label="Loading messages">
            {[1, 2, 3].map((n) => (
              <div key={n} className="msg-row">
                <div className="skeleton" style={{ width: 34, height: 34, borderRadius: 999 }} />
                <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 6 }}>
                  <div className="skeleton" style={{ width: '30%', height: 14 }} />
                  <div className="skeleton" style={{ width: '80%', height: 16 }} />
                </div>
              </div>
            ))}
          </div>
        )}

        {!historyLoading && !historyError && messages.length === 0 && (
          <EmptyState
            title="Start the conversation"
            description="Share an update, ask a teammate a question, or coordinate next steps here."
          />
        )}

        {!historyLoading &&
          messages.map((msg) => {
            const canDelete = !isReadOnly && (isOwner || (user?.id !== undefined && msg.senderId === user.id));
            const isConfirming = confirmDeleteId === msg.id;
            const isSenderOwner = msg.senderId === rally.owner.id;
            const isSelfSender = user?.id !== undefined && msg.senderId === user.id;
            const senderDisplayName = isSelfSender ? user.displayName : msg.senderDisplayName;
            const senderUsername = isSelfSender ? user.username : msg.senderUsername;
            const senderAvatarUrl = isSelfSender
              ? (user.avatarUrl ?? msg.senderAvatarUrl)
              : msg.senderAvatarUrl;

            return (
              <div key={msg.id} style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
                {firstUnreadMessageId === msg.id && (
                  <div className="unread-divider" role="separator" aria-label="Unread messages">
                    <div className="unread-line" />
                    <span className="unread-pill">Unread</span>
                    <div className="unread-line" />
                  </div>
                )}

                <article className="msg-row">
                  <BuilderAvatar
                    displayName={senderDisplayName}
                    avatarUrl={senderAvatarUrl}
                    subtle={msg.senderId !== user?.id}
                  />

                  <div className="msg-body">
                    <div className="msg-meta">
                      <div className="msg-sender-group">
                        {msg.senderId ? (
                          <BuilderIdentityLink
                            userId={msg.senderId}
                            displayName={senderDisplayName}
                            username={senderUsername}
                            className="msg-sender builder-link"
                          />
                        ) : (
                          <span className="msg-sender">{senderDisplayName}</span>
                        )}
                        {isSenderOwner && (
                          <span className="chip chip-neutral" style={{ padding: '1px 8px' }}>
                            Owner
                          </span>
                        )}
                        <span className="msg-time mono-meta">{formatDateTimeShort(msg.createdAt)}</span>
                      </div>

                      {canDelete && !isConfirming && (
                        <button
                          type="button"
                          className="btn-text"
                          style={{ color: 'var(--destructive)' }}
                          onClick={() => setConfirmDeleteId(msg.id)}
                        >
                          Delete
                        </button>
                      )}
                    </div>

                    <p className="msg-text">{msg.content}</p>

                    {isConfirming && (
                      <div className="confirm-box" role="alert">
                        <span className="confirm-text">
                          Delete this message? This cannot be undone.
                        </span>
                        <div style={{ display: 'flex', gap: 8 }}>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            disabled={deleteMutation.isPending}
                            onClick={() => setConfirmDeleteId(null)}
                          >
                            Cancel
                          </button>
                          <button
                            type="button"
                            className="btn btn-destructive-outline btn-sm"
                            disabled={deleteMutation.isPending}
                            onClick={() => deleteMutation.mutate(msg.id)}
                          >
                            {deleteMutation.isPending ? 'Deleting...' : 'Confirm delete'}
                          </button>
                        </div>
                      </div>
                    )}
                  </div>
                </article>
              </div>
            );
          })}
      </div>

      {isReadOnly ? (
        <div className="composer" role="status">
          <p className="field-hint">
            Chat is read-only because this Rally is {rally.status.toLowerCase()}. Past messages are
            preserved above.
          </p>
        </div>
      ) : (
        <form className="composer" onSubmit={handleSubmit}>
          <div className="label-row">
            <label htmlFor="chat-composer-input" className="field-label">
              Message your team
            </label>
            <span className="mono-meta">
              {draft.trim().length} / {MESSAGE_MAX}
            </span>
          </div>

          <textarea
            id="chat-composer-input"
            rows={2}
            className={`control${sendError ? ' is-error' : ''}`}
            value={draft}
            onChange={(e) => handleDraftChange(e.target.value)}
            onKeyDown={handleTextareaKeyDown}
            onBlur={() => emitTypingSignal(false)}
            placeholder="Write a message (Enter to send, Shift+Enter for new line)..."
            aria-invalid={Boolean(sendError)}
          />

          {sendError && <span className="field-error">{sendError}</span>}

          <div className="composer-foot">
            <span className="field-hint" aria-live="polite">
              {activeTypers.length > 0
                ? `${activeTypers.join(', ')} ${activeTypers.length === 1 ? 'is' : 'are'} typing...`
                : isSendingRest
                  ? 'Sending message...'
                  : 'Press Enter to send'}
            </span>
            <button
              type="submit"
              className="btn btn-primary btn-sm"
              disabled={!draft.trim() || isSendingRest}
            >
              <Send size={14} aria-hidden="true" />
              <span>{isSendingRest ? 'Sending...' : 'Send Message'}</span>
            </button>
          </div>
        </form>
      )}
    </section>
  );
}
