import { useEffect, useMemo, useState } from "react";
import { CAlert, CCard, CCardBody, CSpinner } from "@coreui/react";
import { cilChevronBottom, cilChevronRight } from "@coreui/icons";
import CIcon from "@coreui/icons-react";
import { getApiErrorMessage } from "../../api/errors";
import { buildTree, countPeople, fetchOrgChart, initials, type OrgTreeNode } from "./orgChart";
import "./org.css";

/** Same person, same colour, every time. */
const TINTS = ["#4f46e5", "#0891b2", "#059669", "#d97706", "#db2777", "#7c3aed", "#475569"];

function PersonCard({
  node,
  collapsed,
  onToggle,
}: {
  node: OrgTreeNode;
  collapsed: boolean;
  onToggle: () => void;
}) {
  const hasReports = node.reports.length > 0;
  return (
    <div className="org-card">
      <span className="org-avatar" style={{ background: TINTS[node.id % TINTS.length] }} aria-hidden="true">
        {initials(node.name)}
      </span>
      <div className="org-name">{node.name}</div>
      <div className="org-title">{node.designation || "—"}</div>
      {node.department && <span className="badge bg-body-tertiary text-body border org-dept">{node.department}</span>}
      {hasReports && (
        <button
          type="button"
          className="org-toggle"
          aria-expanded={!collapsed}
          aria-label={`${collapsed ? "Show" : "Hide"} the ${node.reports.length} reporting to ${node.name}`}
          onClick={onToggle}
        >
          <CIcon icon={collapsed ? cilChevronRight : cilChevronBottom} size="sm" />
          {node.reports.length}
        </button>
      )}
    </div>
  );
}

function Branch({
  nodes,
  collapsed,
  toggle,
}: {
  nodes: OrgTreeNode[];
  collapsed: Set<number>;
  toggle: (id: number) => void;
}) {
  return (
    <ul>
      {nodes.map((node) => (
        <li key={node.id}>
          <PersonCard node={node} collapsed={collapsed.has(node.id)} onToggle={() => toggle(node.id)} />
          {node.reports.length > 0 && !collapsed.has(node.id) && (
            <Branch nodes={node.reports} collapsed={collapsed} toggle={toggle} />
          )}
        </li>
      ))}
    </ul>
  );
}

export default function OrgChartPage() {
  const [roots, setRoots] = useState<OrgTreeNode[] | null>(null);
  const [error, setError] = useState("");
  const [collapsed, setCollapsed] = useState<Set<number>>(new Set());

  useEffect(() => {
    let cancelled = false;
    fetchOrgChart()
      .then((nodes) => {
        if (!cancelled) setRoots(buildTree(nodes));
      })
      .catch((err) => {
        if (!cancelled) setError(getApiErrorMessage(err, "The org chart could not be loaded."));
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const people = useMemo(() => (roots ? countPeople(roots) : 0), [roots]);

  const toggle = (id: number) =>
    setCollapsed((current) => {
      const next = new Set(current);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });

  return (
    <CCard>
      <CCardBody>
        <div className="d-flex flex-wrap justify-content-between align-items-baseline mb-3">
          <h1 className="h4 mb-0">Org chart</h1>
          {roots && people > 0 && (
            <span className="text-body-secondary small">
              {people} {people === 1 ? "person" : "people"}
            </span>
          )}
        </div>

        {error && <CAlert color="danger">{error}</CAlert>}
        {!roots && !error && (
          <div className="text-center py-5" role="status">
            <CSpinner size="sm" className="me-2" />
            Loading the org chart...
          </div>
        )}
        {roots && roots.length === 0 && (
          <p className="text-body-secondary text-center py-5 mb-0">No employees yet.</p>
        )}
        {roots && roots.length > 0 && (
          <div className="org-scroll" aria-label="Organisation chart">
            <div className="org-tree">
              <Branch nodes={roots} collapsed={collapsed} toggle={toggle} />
            </div>
          </div>
        )}
      </CCardBody>
    </CCard>
  );
}
