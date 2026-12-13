import { CBadge } from "@coreui/react";

/** Every status in the app and its colour: yellow waits, green is done, red is refused. */
const COLORS: Record<string, string> = {
  PENDING: "warning",
  APPROVED: "success",
  REJECTED: "danger",
  CANCELLED: "secondary",
  PRESENT: "success",
  ABSENT: "danger",
  HALF_DAY: "warning",
  ON_LEAVE: "info",
  HOLIDAY: "secondary",
  DRAFT: "secondary",
  FINALIZED: "info",
  PAID: "success",
};

export default function StatusBadge({ status, className }: { status: string; className?: string }) {
  const label = status.charAt(0) + status.slice(1).toLowerCase().replaceAll("_", " ");
  return (
    <CBadge color={COLORS[status] ?? "secondary"} className={className}>
      {label}
    </CBadge>
  );
}
