import type { ReactNode } from "react";
import { cilInbox } from "@coreui/icons";
import CIcon from "@coreui/icons-react";

interface EmptyStateProps {
  title: string;
  hint?: string;
  /** An optional button that fixes the emptiness, such as "Add employee". */
  action?: ReactNode;
}

/** What a table shows when it has no rows: an icon and a sentence, not just plain text. */
export default function EmptyState({ title, hint, action }: EmptyStateProps) {
  return (
    <div className="empty-state text-center py-4">
      <CIcon icon={cilInbox} size="3xl" className="text-body-tertiary mb-2" aria-hidden="true" />
      <div className="fw-semibold">{title}</div>
      {hint && <div className="small text-body-secondary mt-1">{hint}</div>}
      {action && <div className="mt-3">{action}</div>}
    </div>
  );
}
