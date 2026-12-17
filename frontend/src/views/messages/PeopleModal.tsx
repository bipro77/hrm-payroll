import { useEffect, useState } from "react";
import {
  CButton, CFormCheck, CFormInput, CModal, CModalBody, CModalFooter, CModalHeader, CModalTitle,
} from "@coreui/react";
import { getApiErrorMessage } from "../../api/errors";
import { useToast } from "../../components/toast-context";
import { fetchContacts } from "../../messaging/api";
import type { Contact } from "../../messaging/types";

interface Props {
  title: string;
  action: string;
  /** Ask for a group name when more than one person is chosen. */
  nameable?: boolean;
  exclude?: number[];
  onClose: () => void;
  onSubmit: (memberIds: number[], name: string) => Promise<void>;
}

export default function PeopleModal({ title, action, nameable, exclude = [], onClose, onSubmit }: Props) {
  const toast = useToast();
  const [contacts, setContacts] = useState<Contact[]>([]);
  const [search, setSearch] = useState("");
  const [chosen, setChosen] = useState<number[]>([]);
  const [name, setName] = useState("");
  const [busy, setBusy] = useState(false);
  const group = !!nameable && chosen.length > 1;

  useEffect(() => {
    fetchContacts().then(setContacts).catch((e) => toast.error(getApiErrorMessage(e, "Could not load people")));
  }, [toast]);

  const shown = contacts.filter(
    (c) => !exclude.includes(c.id) && `${c.name} ${c.username}`.toLowerCase().includes(search.toLowerCase()));

  async function submit() {
    setBusy(true);
    try {
      await onSubmit(chosen, name.trim());
      onClose();
    } catch (e) {
      toast.error(getApiErrorMessage(e, "Could not save"));
      setBusy(false);
    }
  }

  return (
    <CModal visible onClose={onClose} scrollable>
      <CModalHeader>
        <CModalTitle>{title}</CModalTitle>
      </CModalHeader>
      <CModalBody>
        <CFormInput
          type="search" aria-label="Search people" placeholder="Search people" className="mb-3"
          value={search} onChange={(e) => setSearch(e.target.value)}
        />
        {group && (
          <CFormInput
            aria-label="Group name" placeholder="Group name" className="mb-3" maxLength={80}
            value={name} onChange={(e) => setName(e.target.value)}
          />
        )}
        {shown.map((contact) => (
          <CFormCheck
            key={contact.id}
            id={`contact-${contact.id}`}
            className="mb-2"
            label={contact.publicKey ? contact.name : `${contact.name} (has not set up messaging)`}
            disabled={!contact.publicKey}
            checked={chosen.includes(contact.id)}
            onChange={(e) => setChosen((ids) =>
              e.target.checked ? [...ids, contact.id] : ids.filter((id) => id !== contact.id))}
          />
        ))}
        {shown.length === 0 && <p className="text-body-secondary">Nobody found.</p>}
      </CModalBody>
      <CModalFooter>
        <CButton color="secondary" variant="outline" onClick={onClose}>Cancel</CButton>
        <CButton color="primary" disabled={busy || chosen.length === 0 || (group && !name.trim())} onClick={submit}>
          {action}
        </CButton>
      </CModalFooter>
    </CModal>
  );
}
