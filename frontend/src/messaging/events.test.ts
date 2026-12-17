import { describe, expect, it } from "vitest";
import { parseEvents } from "./events";
import type { RealtimeEvent } from "./types";

describe("parseEvents", () => {
  it("delivers complete events and keeps the unfinished rest", () => {
    const events: RealtimeEvent[] = [];

    const rest = parseEvents(
      ':ping\n\nevent:message\ndata:{"conversationId":4}\n\nevent:call\ndata:{"ca',
      (event) => events.push(event),
    );

    expect(events).toEqual([{ name: "message", data: { conversationId: 4 } }]);
    expect(rest).toBe('event:call\ndata:{"ca');
  });
});
