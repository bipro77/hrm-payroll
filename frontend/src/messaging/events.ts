import API from "../api/axios";
import { getAccessToken } from "../auth/authStorage";
import type { RealtimeEvent } from "./types";

/** Splits a server-sent-event stream into events; returns what is still incomplete. */
export function parseEvents(buffer: string, onEvent: (event: RealtimeEvent) => void): string {
  const blocks = buffer.split("\n\n");
  const rest = blocks.pop() ?? "";
  for (const block of blocks) {
    let name = "";
    let data = "";
    for (const line of block.split("\n")) {
      if (line.startsWith("event:")) name = line.slice(6).trim();
      else if (line.startsWith("data:")) data += line.slice(5).trim();
    }
    if (!name) continue;
    try {
      onEvent({ name, data: data ? JSON.parse(data) : {} });
    } catch {
      // A malformed event is skipped; the next fetch brings the state up to date anyway.
    }
  }
  return rest;
}

/**
 * Keeps one event stream open and reconnects when it drops. `fetch` is used instead of
 * EventSource because the access token has to travel in a header, never in the address.
 */
export function openEventStream(onEvent: (event: RealtimeEvent) => void): () => void {
  const controller = new AbortController();
  const base = import.meta.env.VITE_API_BASE_URL || "/api";

  async function connect(delay: number): Promise<void> {
    if (controller.signal.aborted) return;
    let next = Math.min(delay * 2, 30_000);
    try {
      const response = await fetch(`${base}/events`, {
        headers: { Authorization: `Bearer ${getAccessToken()}` },
        signal: controller.signal,
      });
      if (response.status === 401) {
        // Any API call renews an expired token through the shared interceptor.
        await API.get("/push/config");
        next = 1000;
      } else if (response.ok && response.body) {
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = "";
        for (;;) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer = parseEvents(buffer + decoder.decode(value, { stream: true }), onEvent);
          next = 1000;
        }
      }
    } catch {
      // Offline or the server restarting: try again after the delay.
    }
    if (!controller.signal.aborted) setTimeout(() => void connect(next), delay);
  }

  void connect(1000);
  return () => controller.abort();
}
