/**
 * Derives a WebSocket STOMP endpoint URL (`ws://` or `wss://`) from the HTTP(S) API base URL.
 */
export function buildStompWebSocketUrl(apiBaseUrl: string): string {
  const parsed = new URL(apiBaseUrl);
  const wsProtocol = parsed.protocol === 'https:' ? 'wss:' : 'ws:';
  const basePath = parsed.pathname.replace(/\/+$/, '');
  return `${wsProtocol}//${parsed.host}${basePath}/ws/websocket`;
}
