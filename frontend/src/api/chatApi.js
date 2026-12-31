import { apiHelper } from './apiHelper';

const API_BASE_URL = (import.meta.env.VITE_API_URL || '').replace(/\/+$/, '');

export const chatApi = {
  ask: (question, conversationId = 'default') =>
    apiHelper.post('/api/chat', { question, conversationId }).then((r) => r.data),

  /**
   * Streams SmartSlot Assistant answers over Server-Sent Events (SSE).
   * Emits:
   * - onSources(Array<{ section, score, excerpt }>)
   * - onToken(string)
   * - onDone()
   * - onError(string)
   */
  async askStream(question, { conversationId = 'default', onSources, onToken, onDone, onError, signal } = {}) {
    const response = await fetch(`${API_BASE_URL}/api/chat/stream`, {
      method: 'POST',
      credentials: 'include',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
      },
      body: JSON.stringify({ question, conversationId }),
      signal,
    });

    if (!response.ok || !response.body) {
      let message = 'Sorry, the assistant is temporarily unavailable. Please try again shortly.';
      try {
        const errJson = await response.json();
        if (errJson?.message) message = errJson.message;
      } catch {
        // ignore non-JSON error body
      }
      onError?.(message);
      return;
    }

    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    let finished = false;

    const dispatchBlock = (block) => {
      const lines = block.split(/\r?\n/);
      let eventName = 'message';
      const dataLines = [];

      for (const line of lines) {
        if (line.startsWith('event:')) {
          eventName = line.slice(6).trim();
        } else if (line.startsWith('data:')) {
          dataLines.push(line.slice(5).trim());
        }
      }

      if (dataLines.length === 0) return;
      const rawData = dataLines.join('\n');

      let parsed = rawData;
      try {
        parsed = JSON.parse(rawData);
      } catch {
        // leave plain string
      }

      if (eventName === 'sources') {
        onSources?.(Array.isArray(parsed) ? parsed : []);
      } else if (eventName === 'token') {
        if (parsed?.text) onToken?.(parsed.text);
      } else if (eventName === 'error') {
        finished = true;
        onError?.(parsed?.message || 'Sorry, something went wrong while responding.');
      } else if (eventName === 'done') {
        finished = true;
        onDone?.();
      }
    };

    while (true) {
      const { value, done } = await reader.read();
      if (done) break;

      buffer += decoder.decode(value, { stream: true });
      const blocks = buffer.split(/\r?\n\r?\n/);
      buffer = blocks.pop() || '';
      for (const block of blocks) {
        if (block.trim()) dispatchBlock(block);
      }
    }

    if (buffer.trim()) {
      dispatchBlock(buffer);
    }

    if (!finished) {
      onDone?.();
    }
  },

  getHistory: (conversationId = 'default') =>
    apiHelper.get('/api/chat/history', { conversationId }).then((r) => r.data),
  clearHistory: (conversationId = 'default') =>
    apiHelper.delete('/api/chat/history', undefined, {}, { conversationId }).then((r) => r.data),
  status: () => apiHelper.get('/api/chat/status').then((r) => r.data),
  reindex: () => apiHelper.post('/api/admin/chat/reindex').then((r) => r.data),
};
