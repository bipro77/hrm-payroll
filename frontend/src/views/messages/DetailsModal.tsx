import { useEffect, useState } from "react";
import { CButton, CFormInput, CInputGroup, CModal, CModalBody, CModalHeader, CModalTitle } from "@coreui/react";
import { getApiErrorMessage } from "../../api/errors";
import { useToast } from "../../components/toast-context";
import * as api from "../../messaging/api";
import type { Me } from "../../messaging/conversationKeys";
import { safetyNumber } from "../../messaging/crypto";
import type { Conversation } from "../../messaging/types";
import PeopleModal from "./PeopleModal";
import { titleOf } from "./conversationTitle";

interface Props {
  conversation: Conversation;
  me: Me;
  onClose: () => void;
  onLeft: () => void;
}

/** Members, safety numbers, and group management. */
export default function DetailsModal({ conversation, me, onClose, onLeft }: Props) {
  const toast = useToast();
  const [numbers, setNumbers] = useState<Record<number, string>>({});
  const [name, setName] = useState(conversation.name ?? "");
  const [adding, setAdding] = useState(false);
  const self = conversation.members.find((m) => m.username === me.username);
  const group = conversation.type === "GROUP";
  const owner = group && self?.userId === conversation.createdBy;

  useEffect(() => {
    Promise.all(conversation.members
      .filter((m) => m.publicKey && m.username !== me.username)
      .map(async (m) => [m.userId, await safetyNumber(me.publicKey, m.publicKey!)] as const))
      .then((pairs) => setNumbers(Object.fromEntries(pairs)))
      .catch(() => {});
  }, [conversation, me]);

  const run = (action: () => Promise<unknown>) =>
    action().catch((e) => toast.error(getApiErrorMessage(e, "Could not save")));

  if (adding) {
    return (
      <PeopleModal
        title="Add people" action="Add" exclude={conversation.members.map((m) => m.userId)}
        onClose={() => setAdding(false)}
        onSubmit={async (ids) => { await api.addMembers(conversation.id, ids); }}
      />
    );
  }

  return (
    <CModal visible onClose={onClose} scrollable>
      <CModalHeader>
        <CModalTitle>{titleOf(conversation, me.username)}</CModalTitle>
      </CModalHeader>
      <CModalBody>
        {owner && (
          <CInputGroup className="mb-3">
            <CFormInput aria-label="Group name" maxLength={80} value={name} onChange={(e) => setName(e.target.value)} />
            <CButton color="primary" variant="outline" disabled={!name.trim()}
              onClick={() => run(async () => {
                await api.renameConversation(conversation.id, name.trim());
                toast.success("Renamed");
              })}>
              Rename
            </CButton>
          </CInputGroup>
        )}
        <p className="small text-body-secondary">
          To be sure nobody is in the middle, compare a safety number with that person face to face or
          over a call. Both of you should see the same digits.
        </p>
        <ul className="list-unstyled">
          {conversation.members.map((member) => (
            <li key={member.userId} className="d-flex justify-content-between align-items-start gap-2 mb-3">
              <div>
                <div>{member.name}{member.username === me.username && " (you)"}</div>
                {numbers[member.userId] && <code className="small">{numbers[member.userId]}</code>}
              </div>
              {owner && member.username !== me.username && (
                <CButton color="danger" size="sm" variant="ghost"
                  onClick={() => run(() => api.removeMember(conversation.id, member.userId))}>
                  Remove
                </CButton>
              )}
            </li>
          ))}
        </ul>
        {owner && <CButton color="primary" variant="outline" className="me-2" onClick={() => setAdding(true)}>Add people</CButton>}
        {group && self && (
          <CButton color="danger" variant="outline"
            onClick={() => {
              if (window.confirm("Leave this group?")) {
                run(async () => { await api.removeMember(conversation.id, self.userId); onLeft(); });
              }
            }}>
            Leave group
          </CButton>
        )}
      </CModalBody>
    </CModal>
  );
}
