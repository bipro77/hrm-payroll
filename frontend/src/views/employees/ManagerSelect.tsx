import { useEffect, useState } from "react";
import { CFormLabel, CFormSelect } from "@coreui/react";
import { fetchOrgChart, type OrgNode } from "../org/orgChart";

interface Props {
  id: string;
  value: number | null | undefined;
  /** The employee being edited, who cannot report to themselves. */
  excludeId?: number;
  onChange: (managerId: number | null) => void;
}

/** "Reports to": everyone who works here, or nobody for the top of the chart. */
export default function ManagerSelect({ id, value, excludeId, onChange }: Props) {
  const [people, setPeople] = useState<OrgNode[]>([]);

  useEffect(() => {
    let cancelled = false;
    fetchOrgChart()
      .then((nodes) => {
        if (!cancelled) setPeople(nodes);
      })
      // Without the list the field still works for "nobody", and the server checks every choice.
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <div className="mb-3">
      <CFormLabel htmlFor={id}>Reports to</CFormLabel>
      <CFormSelect
        id={id}
        value={value ?? ""}
        onChange={(event) => onChange(event.target.value ? Number(event.target.value) : null)}
      >
        <option value="">Nobody (top of the chart)</option>
        {people
          .filter((person) => person.id !== excludeId)
          .map((person) => (
            <option key={person.id} value={person.id}>
              {person.name}
              {person.designation ? `, ${person.designation}` : ""}
            </option>
          ))}
      </CFormSelect>
    </div>
  );
}
