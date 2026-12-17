import type { Conversation } from "../../messaging/types";

export function titleOf(conversation: Conversation, myUsername: string): string {
  if (conversation.type === "GROUP") return conversation.name ?? "Group";
  return conversation.members.find((m) => m.username !== myUsername)?.name ?? "Conversation";
}
