import { useCallback, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import {
  CBadge, CButton, CCard, CCardBody, CTable, CTableBody, CTableDataCell, CTableHead, CTableHeaderCell, CTableRow,
} from "@coreui/react";
import { getApiErrorMessage } from "../../api/errors";
import { getUsername } from "../../auth/authStorage";
import { useToast } from "../../components/toast-context";
import { fetchCallHistory } from "../../messaging/api";
import { useMessaging } from "../../messaging/context";
import type { Call } from "../../messaging/types";

function duration(call: Call): string {
  if (!call.answeredAt || !call.endedAt) return "—";
  const seconds = Math.round((Date.parse(call.endedAt) - Date.parse(call.answeredAt)) / 1000);
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, "0")}`;
}

export default function CallHistoryPage() {
  const toast = useToast();
  const { conversations, joinCall, subscribe } = useMessaging();
  const [calls, setCalls] = useState<Call[]>([]);
  const [page, setPage] = useState(0);
  const [pages, setPages] = useState(0);
  const username = getUsername();
  const myIds = conversations.flatMap((c) => c.members).filter((m) => m.username === username).map((m) => m.userId);

  const load = useCallback(() => {
    fetchCallHistory(page)
      .then((result) => {
        setCalls(result.content);
        setPages(result.totalPages);
      })
      .catch((e) => toast.error(getApiErrorMessage(e, "Could not load calls")));
  }, [page, toast]);

  useEffect(() => {
    load();
    return subscribe((event) => {
      if (event.name === "call") load();
    });
  }, [load, subscribe]);

  const join = (call: Call) =>
    joinCall(call).catch((e) =>
      toast.error(getApiErrorMessage(e, e instanceof Error ? e.message : "Could not join")));

  return (
    <CCard>
      <CCardBody>
        <h1 className="h5">Calls</h1>
        <CTable responsive align="middle">
          <CTableHead>
            <CTableRow>
              <CTableHeaderCell>With</CTableHeaderCell>
              <CTableHeaderCell>Type</CTableHeaderCell>
              <CTableHeaderCell>When</CTableHeaderCell>
              <CTableHeaderCell>Duration</CTableHeaderCell>
              <CTableHeaderCell />
            </CTableRow>
          </CTableHead>
          <CTableBody>
            {calls.map((call) => {
              const missed = call.participants.some((p) => myIds.includes(p.userId) && p.status === "MISSED");
              return (
                <CTableRow key={call.id}>
                  <CTableDataCell>
                    <Link to={`/messages/${call.conversationId}`}>{call.title}</Link>{" "}
                    {missed && <CBadge color="danger">Missed</CBadge>}
                  </CTableDataCell>
                  <CTableDataCell>{call.group ? "Group " : ""}{call.video ? "video" : "audio"}</CTableDataCell>
                  <CTableDataCell>{new Date(call.createdAt).toLocaleString()}</CTableDataCell>
                  <CTableDataCell>{duration(call)}</CTableDataCell>
                  <CTableDataCell className="text-end">
                    {call.status !== "ENDED" && (
                      <CButton color="success" size="sm" className="text-white" onClick={() => join(call)}>
                        Join
                      </CButton>
                    )}
                  </CTableDataCell>
                </CTableRow>
              );
            })}
          </CTableBody>
        </CTable>
        {calls.length === 0 && <p className="text-body-secondary">No calls yet.</p>}
        {pages > 1 && (
          <div className="d-flex gap-2">
            <CButton color="secondary" variant="outline" size="sm" disabled={page === 0}
              onClick={() => setPage(page - 1)}>Previous</CButton>
            <CButton color="secondary" variant="outline" size="sm" disabled={page + 1 >= pages}
              onClick={() => setPage(page + 1)}>Next</CButton>
          </div>
        )}
      </CCardBody>
    </CCard>
  );
}
